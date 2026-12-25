# ducky's Electric Angel's Blessing: the Duet build (2026-12-12)

> **2026-12-25: this is the first build, kept for the rules, numbers and Kyle's test notes. How the leek LOOKS now is the V2**
> (branch `ducky-v2`, pack 1.0.64, client mod 0.4.8): real 3D leek, Quaver, hologram, body clips and new effects for every skill, on Java and
> Bedrock. See `tools/weapons/leek_v2/PROGRESS.md`. The placeholder leek and `fx/DuckyFx` are gone. The item is an amethyst shard, not a stick.

**Branch `ducky-duet`**, stacked on `miriyoku-duet` (which is stacked on `narashi-duet`), so dev keeps all three untested
builds at once. Worktree `D:\Projects\House of EL\Plugin-Source-Ducky`. Not merged, not pushed; dev server only.
Kyle's queue (2026-12-11): Narashi → miriyoku → ducky → Hadal Knell. **Merge order:** narashi, miriyoku, then ducky.

## Status: BUILT ON A PLACEHOLDER LEEK + HEADLESS-CHECKED. NOTHING SEEN IN-GAME
His weapon had no asset and no code before this: everything here is new, on a **placeholder 16x16 pixel leek** (Leek
and Aura forms). Build green (HEL-Weapons 97 tests, 0 failures); dev restarted headless after each piece with nobody
online; boot clean (usual MythicMobs / Denizen lines); `/hel weapon duet-test all`: **94 checks for all three weapons,
0 failures**. Most of his kit is driven by him moving / taking damage, so those parts are checked as rules (unit tests)
and with test mobs; the feel is for ducky + Kyle.

## What was built (one commit each)
| Commit | Piece |
|---|---|
| `450b88a` | Item (placeholder leek, Geyser mapping `ducky_leek.json`) + Leek / Aura Mode on F; generic `CombatListener.ROUTES`; pack **1.0.27** |
| `2697eab` | Note Bullets + jetpack / recoil + Notes x Big Bubble |
| `a2d3a69` | Return to 39 s Ago (3.9 a day) + `DuckyRules` |
| `57a47a6` | 0.39 m/s² speed ramp + Sparkly Molotovs |
| `d3410c3` | All Might Chop + Three Nines |
| `36a1183` | Hidden: Leek Pearl |
| `a3f9a69` | Hidden: Concert |
| `cfd9a77` | Hidden: Encore |
| `039ff7f` | Hidden: Glowing Elytra |
| `4d2b438` | duet-test probe fix |

## How it works (config `ducky:` in `plugins/HEL-Weapons/config.yml`)
- **Item:** `/hel weapon give <player> ducky_leek`. Stick underneath (never placeable), hold-to-use, item models
  `hel_weapons:ducky_leek` / `ducky_aura`. No melee in either mode (vanilla hit cancelled as for every weapon).
- **Modes (F):** with the leek in hand, F starts the channel: 1.5 s of teal pixels building around him, then a hard
  light-blue flash (white / teal chunks) and the switch; 10 s cooldown. The mode is the item's form; Aura Mode counts
  while the Aura leek is anywhere in his inventory.
- **Note Bullets (Leek Mode):** left click = a note; holding right click keeps firing (130 ms cap). 39 b/s, 39 blocks,
  1 chip damage, server-simulated. Firing at pitch ≥ 60° down lifts him (+0.39 a note, vertical speed ≤ 0.78, no fall
  damage); firing at a wall within 3.9 pushes him back 0.39. A note reaching Narashi's Big Bubble **feeds** it (never pops it).
- **Return to 39 s Ago (Aura passive):** a killing hit / the void → back where he was 39 s ago with that health; 3 full
  returns a real-life day + the 4th at 90%, stored on him. Unsafe old spots skipped for the next newer safe one. A
  Totem of Undying in a hand goes first.
- **0.39 m/s² + Sparkly Molotovs (Aura):** chained sprint-jump landings: +3.9% speed a landing from the 3rd, cap +59%.
  Every stacked landing: molotov radius 1 → 3.9 and damage 1 → 9 with the stack (ring at the bigger sizes); enemies only,
  no blocks. Broken by any hit that actually hurts him (a fully soaked Bubble Shield hit keeps it), 0.6 s on the
  ground, or leaving Aura Mode.
- **All Might Chop + Three Nines (Aura, hold right click):** rooted stance up to 3.9 s; a giant Aura leek grows above
  him; damage he takes in the stance is counted at the LOWEST priority (before Pact or anything else: Pact × Chop) and
  still hurts him; release / timeout → the leek slams 3 blocks in front: that damage (no base, cap 39) to enemies within
  3.9, ring + knockback. 9 s cooldown.
- **Leek Pearl (hidden):** sneak + right click in Leek Mode throws an Ender Pearl that looks like his leek; 9 s cooldown.
- **Concert (hidden):** a Note Bullet hitting a note block plays its instrument + pitch.
- **Encore (hidden):** 39 hits in a row without a miss: note burst, a 7-note jingle, mobs within 6 stunned (no AI) 39 ticks.
- **Glowing Elytra (hidden):** in Aura Mode his worn elytra uses the pack's turquoise wings (Java only).

| Key | Default |
|---|---|
| `modes.channel-seconds` / `cooldown-ms` | 1.5 / 10000 |
| `note-bullets.min-gap-ms` / `speed` / `range` / `damage` / `hit-radius` / `max-live` | 130 / 1.95 / 39 / 1.0 / 0.3 / 39 |
| `note-bullets.jetpack.min-pitch` / `lift` / `max-vertical-speed` | 60 / 0.39 / 0.78 |
| `note-bullets.recoil.wall-range` / `push` | 3.9 / 0.39 |
| `return-39.enabled` / `seconds` / `full-returns` / `last-share` | true / 39 / 3 / 0.9 |
| `sonic-speed.enabled` / `step` / `cap` / `reset-ms` | true / 0.039 / 0.59 / 600 |
| `sonic-speed.molotov.min-radius` / `max-radius` / `min-damage` / `max-damage` | 1.0 / 3.9 / 1.0 / 9.0 |
| `chop.enabled` / `max-stance-seconds` / `damage-cap` / `radius` / `slam-distance` / `knockback` / `cooldown-ms` | true / 3.9 / 39 / 3.9 / 3 / 0.9 / 9000 |
| `leek-pearl.enabled` / `cooldown-ms` / `speed` | true / 9000 / 1.5 |
| `concert.enabled` | true |
| `encore.enabled` / `hits` / `radius` / `stun-ticks` | true / 39 / 6 / 39 |
| `glowing-elytra.enabled` | true |

## Effects
Miku teal on the Style Guide structure (white-hot highlight, turquoise body, deep teal depth), crisp pixels, no glow.
Art `tools/weapons/make_leek_fx.py` (leek icons, note sprite, elytra wings) + a teal chunk sheet in `make_bubble_fx.py`.
Bedrock viewers: `hel_weapons:note` (moving note sprite), `chop_ring`, shared `pop_teal` chunks. Java (ducky himself):
the vanilla note particle in turquoise + crisp dust, item crumbs for chunks, the giant leek as an item_display.

## Shared files touched
`CombatListener.java` (new generic `ROUTES` map: a weapon whose skills include a registered id gets its swings / uses
there and keeps its item use; nothing else changed), `HELWeapons.java` (weapon + skill registration), `config.yml`,
`tools/weapons/port_spike_packs.py` (`ducky_fx`, `ducky_mapping`, teal sheet, BEDROCK_VERSION **1.0.27**),
`tools/weapons/make_bubble_fx.py` (teal chunk sheet). New Geyser mapping file `custom_mappings/ducky_leek.json`.
Not touched: WeaponItems, ScytheNoMining, FormService, HEL-WeaponsExt, client mods.

## Dev server (backups `plugin-backups/ducky-duet-20261212/`)
| File | Before (miriyoku build) | After |
|---|---|---|
| `HEL-Weapons-0.1.0-SNAPSHOT.jar` | `ac3edac69677` | `6bb5c66eac82` |
| `HEL-Weapons.mcpack` | 1.0.26 `116e35b11ec8` | **1.0.27** `89e6a7d7b9b0` |
| `HEL-Weapons-Java.zip` | `b6db7ab10f08` | `6e666b13aafc` |
| `custom_mappings/ducky_leek.json` | — | new |
| `HEL-Weapons/config.yml` | `HEL-Weapons-config.before-ducky-block.yml` | `ducky:` block appended |

## Decisions Duet made (22)
1. Placeholder 16x16 pixel leek (Leek / Aura forms) on a stick base, until a real model exists.
2. F starts a 1.5 s channel, then the switch; 10 s cooldown (kit: "keeping the channel glow + light-blue flash").
3. Aura Mode counts while the Aura leek is anywhere in his inventory ("equipped as a buff").
4. Leek Mode: left click fires one note; holding right click keeps firing (needed for a usable jetpack).
5. Note numbers: 39 b/s, 39 blocks, 1 chip damage, 130 ms cap, 39 notes alive per player.
6. Jetpack at pitch ≥ 60° down, +0.39 a note, vertical speed ≤ 0.78; recoil from a wall within 3.9, push 0.39.
7. "Day" for the 3.9 limit = the server's calendar day (the PC's clock, UTC+8).
8. Return safety: lava / fire / inside blocks / over 40+ blocks of air → use the next newer safe spot.
9. A Totem of Undying in a hand is used first (vanilla); Return to 39 doesn't fire then.
10. Speed stack resets after 0.6 s on the ground (stopped hopping) or leaving Aura Mode.
11. Molotov scale: radius 1 → 3.9, damage 1 → 9 (Harming II's 6 sits in the middle).
12. "Breaks when hit" = any hit that leaves damage after shields; fully soaked hits keep the stack.
13. Chop stance: max 3.9 s (the kit's proposal), rooted with movement + jump modifiers.
14. Chop damage cap 39 (kit: "cap deferred").
15. Chop impact 3 blocks in front, radius 3.9, knockback 0.9, cooldown 9 s.
16. Three Nines counts raw damage at the LOWEST priority (before Pact / Bubble Shield).
17. Leek Pearl cooldown 9 s; the pearl flies as his leek.
18. Concert plays the note itself (instrument + pitch) and a note particle.
19. Encore miss = a note that ends without hitting a mob; stun = no AI for 39 ticks, radius 6.
20. Encore jingle: 7 rising bell notes (original).
21. Glowing Elytra = an equipment-asset swap on his worn elytra (Java); restored when Aura ends / he leaves.
22. Bedrock viewers: notes as pack sprites, the giant leek as a rising chunk column (no Bedrock model of the leek).

## Not built / known gaps
- Real leek model, animations, item rules: out of scope. Bedrock viewers see the placeholder icon.
- Threat tags: no shared system. Pact × Chop and Bubble Shield × Sonic Speed work through the priorities above but have
  not been seen together in-game.
- The Chop's stance uses `isHandRaised` (held right click); a very short click may start and end it at once (tiny slam).
- Notes x Big Bubble's "spread includes notes": the spread counts notes but shows only bubbles.
- Glowing Elytra is Java-only; after a crash during Aura Mode the worn elytra is reset by the half-second check the next
  time he is online outside Aura Mode.

## Round 2 (2026-12-14, Kyle's first test notes) - branch `narashi-round2` - pack 1.0.33
| Note | Done |
|---|---|
| 1: mode-switch channel animation not enough | Channel 1.5 -> **2.0 s**; the Aura Mode rings start big (2.6x) and close in on him, electric teal bolts crackle round him more and more often, sparks rise, a chime climbs; then a flash of **8 bolts**, chunks and a ground ring. |
| 2: Aura Mode leek looks bland | The Aura leek is **animated** on Java (a white spark crawls round its turquoise outline, sparkles blink, the leaves glow teal); Bedrock's icon is its first frame. |
| 3, 8: aura on him in Aura Mode, standard style, his colours | **3D aura** (`tools/weapons/make_ducky_fx.py`): pixel eighth-notes and teal / pink cubes on two tilted rings spinning round his body (Bedrock `hel_weapons:ducky_aura`, own spin animation; Java model `fx/ducky_aura`, turned by the server and glided by the client), teal sparks rising off him, a note floating up now and then. It follows him (not a passenger: a player carrying one can't change worlds, which would break waystones). |
| 4: vary the note tones, Miku's range | Kyle 2026-12-14: random, not a tune. Each Note Bullet plays a random pitch on the A major pentatonic from A3 to F#5 (`DuckyRules.MIKU_SEMITONES`), pling + a soft bell. The Encore keeps its own jingle. |
| 5: Sprint-jump effects in the standard style + much faster | Sonic Speed **+13% a landing up to +117%** (was +3.9% / +59%); electric teal **bolts trail him** while the stack is up (more often as he speeds up) and **every landing bursts** (ring + 2-8 bolts + chunks; the molotov damage is unchanged). |
| 6: third person during the Chop channel | **Not built.** Kyle said yes, but only after the other session's unsaved client-mod (`fabric/`) work is saved; on 2026-12-14 those 8 files were still uncommitted in the main checkout. |
| 7: Encore freeze longer | 39 -> **117 ticks** (about 6 s). |

Decisions: the channel is 2 s (more room for the bigger animation; `modes.channel-seconds`); the aura spins as one
piece on Java (Bedrock spins its two rings opposite ways); bolts reuse miriyoku's six bolt shapes in teal with pink
sparks on the forks. Headless checks 118 OK / 0 FAIL (the aura and channel only show with a real player: in-game check).
Dev backups `plugin-backups/ducky-r2-20261214/`.

### Chop third person (round 2 note 6) - built 2026-12-14
The Java client mod's 26.3 port (8 files left uncommitted in the main checkout by another session) was saved verbatim
as branch `fabric-26.3-port` (worktree `Plugin-Source-Fabric`; the main checkout is untouched). On top of it,
`fabric-chop-camera` = client mod **0.3.3**: `houseofel:weapon` op 6 CAMERA (`ChopCamera`): third person from behind
when the stance starts, his own camera back 15 ticks after the slam (at once if the stance is cancelled; on its own
after 8 s or on disconnect as a safety net). Plugin side: `ClientChannel.cameraBytes`, `AllMightChop.camera`. Clients
without 0.3.3 just stay in first person. Install: `fabric/build/libs/HEL-GUI-0.3.3.jar` into the Java instance's mods
folder, replacing the older HEL-GUI jar.

## Round 3 (2026-12-14, Kyle's second notes) - pack 1.0.34, client mod 0.3.4
| Note | Done |
|---|---|
| 1: aura blocks the first-person view | Rings flatter (tilts 6 / -8 deg, notes and cubes within +-0.5 block) and centred 0.5 above his feet: foot to waist. The channel still closes in round his chest. |
| 2: speed broken when attacked | `sonic-speed.hurt-breaks: false` (was always on). |
| 3: bigger blast | Molotov radius 2.0..7.8 (was 1.0..3.9); damage unchanged. |
| 4: longer uptime | On the ground the speed holds 4 s after the last sprint-jump landing (`reset-ms` 600 -> 4000); a plain landing no longer resets it. |
| 5: fade, not gone | After the hold it drops one landing's worth every 0.5 s (`decay-step-ms`), from the cap about 4.5 s; leaving Aura Mode still ends it at once. |
| 6: Chop camera twice as far, moving out | Client mod 0.3.4 (`fabric-chop-camera`): `CameraDistanceMixin` scales the third-person distance (`Camera.getMaxZoom`, so walls still pull it in) by 2x at once, easing out to 3.5x over the 3.9 s stance. |

## Round 4 (2026-12-15, Kyle's Chop notes) - pack 1.0.35
Item displays draw items mirrored left-right, which is why the leek stood up in the channel but slammed sideways.
`engine/ChopSwing` (unit-tested): rear back 10 ticks (42 deg), hang 4, crash down 5 accelerating, vertical, straight
ahead, bounce, rest 12, shrink. It turns about the bulb end in his hands. Damage lands on the impact tick (19 ticks after
release; hits taken during the swing still count), dirt flies along the whole leek, two rings, 8 bolts, a camera kick.
Bedrock viewers see the giant leek for the first time (`leek_rise`, `leek_slam`, same timing).

## Round 5 (2026-12-15) - pack 1.0.36
- Impact wider: dirt jumps along the leek and 3.6 blocks to both sides, then a shockwave rolls out to `chop.impact-width`
  (9 blocks) over 9 ticks, following the ground, with rings and 12 bigger bolts. Look only: damage stays `radius` 3.9.
- Bedrock's leek lay flat: the sprite's quarter turn had the wrong sign (+45 -> -45).

2026-12-16: Chop damage radius 3.9 -> 6 (Kyle), to match the 9-block impact look.

## Leek V2 (2026-12-24 / 25) - pack 1.0.64, client mod 0.4.8
Look only, with one change of rules, Kyle's decision 6: **Return to 39 s Ago ends the Chop**, in the stance and in the swing. No slam, the damage taken is
forgotten, and if the slam had not landed yet no cooldown is spent. Before, he was still rooted after the teleport and slammed at the new place.
New setting `chop.leek`: `hands` (default, the giant leek follows his hands) or `fixed` (0.45 blocks ahead of him). Look only.
Also fixed: a server stop in the middle of a Chop ended HEL-Weapons' shutdown with an error, so KyutiCorgi's and miriyoku's progress since the last save
was not written.
