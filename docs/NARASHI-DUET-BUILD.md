# Narashi's Sunset Bubbler: the Duet build (2026-12-11)

**Branch `narashi-duet`** (from `dev` at `1e73db3`), its own worktree `D:\Projects\House of EL\Plugin-Source-Narashi`.
Not merged into dev, not pushed. Deployed on the dev server only (`Local Dev Server 26.3`). Live untouched.
Staff = the placeholder (16x16 icon on Bedrock, blaze rod on Java).

## Status: BUILT + HEADLESS-CHECKED. NOTHING SEEN IN-GAME YET
Everything below is built and runs without errors on dev; nobody has played it. "Feel and looks" are Kyle's call in
his test phase (vault: `Plugin/Weapons/House of EL — Narashi Test Script (Duet).md`).

Checks per piece: build green (HEL-Weapons + HEL-WeaponsExt: 103 unit tests, 0 failures), dev server restarted headless
with nobody online, boot clean (only the usual MythicMobs / Denizen errors on 26.3, plus other plugins' GitHub update
checks), then `/hel weapon narashi-test <part>` over RCON: **50 checks, 0 failures** on the final build. `/hel weapon
give` needs an online player, so with nobody online it was only checked to answer ("not online").

## What was built (one commit each)
| Commit | Piece |
|---|---|
| `d2b420f` | Effects kit: pixel-art generator, Bedrock pack **1.0.25**, Java pack art, `fx/BubbleFx`; Bubble Stream's placeholder dust + soap foam replaced; HEL-WeaponsExt: `gold_dust` entity + particle `except` |
| `c78e61b` | Lather + Slippery (`Soap`) + the `narashi-test` command |
| `37c7bfc` | Big Bubble: long-hold control, grow, float, pop (contact / any player's hit / projectile / lifetime), explosion, 50-block chain pop |
| `9e37aed` | Feeding + 3 pop stages + Bubble Barrage + purple auto-burst; hook for ducky's Note Bullets |
| `8de8945` | Bloom Pop |
| `daa3256` | Bubble Shield |
| `204b74e` | Bubble Lift |
| `0799c60` | Deep Breath |
| `927d8b1` | Hidden: Bubble Carry (+ Bubble Trap) |
| `efd5ec5` | Hidden: Creeper Scare |
| `3794920` | Hidden: Fire Fizz |
| `904e0e0` | Hidden: Sunset Shimmer |
| `8099009` | Fix: only a real hold counts toward Big Bubble (taps on blocks never add up) |

Roll back one piece: `git revert <commit>`. Every skill plugs into Bubble Stream through `BubbleStream.Hooks` and has an
`enabled` switch (or its own config block), so turning one off needs no code.

## How it works
- **Controls** (Kyle 2026-12-11): a tap / short hold fires Bubble Stream as before. Holding past
  `controls.big-bubble-hold-seconds` (1.5 s) stops the stream and grows a Big Bubble at the staff head; letting go sends
  it. Crouched: no stream, no Big Bubble; crouch + hold (250 ms) = Bubble Lift. A hold = the hand raised (the staff is a
  hold-to-use item) or a held block hit; single taps (also taps on blocks) never add up to a hold.
- **Lather / Slippery** (`Soap`): every stream hit soaps for 10 s; +1 Lather stack at most every 750 ms, max 3. Soaped
  enemies get Slowness I and take +20% from any player's hit (capped at +3 a hit, never stacking). Foam marker: 2 / 4 / 6
  small foam bubbles by stack.
- **Big Bubble** (`BigBubble`): grows from radius 0.5 to 1.4 over 1.5 s; floats at 2.4 b/s toward her aim target (else
  the nearest enemy within 24, else the way she looked). Pops on enemy contact, any player's melee swing reaching it,
  any player's projectile, or after 15 s. Explosion: enemies within 4.5 + radius take 10 and are pushed; players are only
  pushed; no blocks. Then every soaped enemy within 50 blocks of Narashi pops for its Lather damage (4 / 6 / 8),
  rippling out 4 a tick. One floating Big Bubble per player; while it floats, a long hold keeps streaming (to feed it).
- **Feeding** (`BubbleFeeding`): each of her stream bubbles that reaches a floating Big Bubble = 1 feed; it rises 0.12
  a feed, holds that height 1.2 s, then settles back toward its target. Stage at the pop: unfed = explosion + chain pop;
  partly fed = explosion + chain pop + a 360-degree spread of 6..24 stream bubbles (by feed; they soap and hurt, never
  feed); fully fed (24) = purple + 3D gold dust; popping it = **Bubble Barrage** (30 drops over 2.5 s in a 7-block circle:
  enemies -3, allies +2 HP) + chain pop; nobody pops it = auto-burst into Barrage after 6 s.
- **ducky's Note Bullets** (hook only): `HELWeapons#narashiFeeding().feedFromNotes(shooter, world, from, dir, len, amount)`
  feeds a Big Bubble a note segment reaches (returns true = remove the note). Counted separately (`notesFed`) for the
  spread. Nothing calls it yet.
- **Bloom Pop** (`BloomPop`): each feed tries one vanilla flower within 1.5 blocks under the bubble (max 12 a bubble).
  Only on GRASS_BLOCK / DIRT / COARSE_DIRT / PODZOL / ROOTED_DIRT with AIR above; never replaces anything; placed as a
  real placement by Narashi (BlockPlaceEvent after setting it; refused = undone), so protection plugins and CoreProtect
  see it.
- **Bubble Shield** (`BubbleShield`): her stream bubbles that hit another player: +1 shield a bubble, max 8, 6 s after
  the last top-up; soaks damage until used up (pops in chunks); no fall damage while up. Drawn for everyone but that
  player.
- **Bubble Lift** (`BubbleLift`): crouch + hold: column at her feet, radius 1.5, 8 high, 6 s, one per player. Players
  inside: Levitation IV; at the top / leaving mid-air / when it ends: Slow Falling 6 s.
- **Deep Breath** (`DeepBreath`): while she carries the staff anywhere in her inventory, underwater players within 8 of
  her (her too) get 40 air a second (drowning takes 20). Foam bubbles rise from helped heads; nothing on land.
- **Bubble Carry / Trap** (`BubbleCarry`): stream bubbles on animals / water mobs / villagers (config) make them circle
  around her until she pops them by shooting them again (reworked 2026-12-22, see the end; max 3; let go beyond 24
  blocks, on logout and world change; set down with Slow Falling). Never tamed
  pets or NPCs. A 3-stack-lathered hostile hit again floats helplessly (no AI, no gravity) 3 s, 12 s cooldown a mob,
  bosses never. Tagged `hel_bubble_carried`; a crash mid-carry is undone when the chunk loads.
- **Creeper Scare** (`CreeperScare`): while she carries the staff, creepers within 10 can't target her or anyone near
  her, drop their target and run 10 blocks away.
- **Fire Fizz** (`FireFizz`): her bubbles put out burning players they reach, and FIRE / SOUL_FIRE blocks they fly
  through or just above (then pop). Campfires / candles untouched. Steam = rising pixel chunks.
- **Sunset Shimmer** (`SunsetShimmer`): world time 11800-13800: all her bubbles use the warmer band sheets, sparks blink
  on stream bubbles and on the Big Bubble's edge. Purple stays purple.
- **Threat tags + synergies**: **not built, no shared system yet** (HEL-Weapons has `SkillTag` on skill definitions but
  no threat service reads them; no synergy framework). Exceptions, both inside her own code: the Notes x Big Bubble feed
  hook, and Shield absorbing hits (Bubble Shield x Sonic Speed needs ducky's weapon).

## Effects (Style Guide -> Narashi; art `tools/weapons/make_bubble_fx.py`, packs `tools/weapons/port_spike_packs.py`)
Crisp hard-alpha pixels; outline = plum edge + sunset bands (amber, coral, pink, violet) shifting one arc every 4 ticks;
inside fully clear; cute shine (white arc + dot, top left) and a pale-gold glint; purple ramp for full feed; warmer
ramp for Sunset Shimmer; pops = hard chunks crumbling in 3 steps (full, eroded, one pixel), no starbursts.
- **Bedrock** (pack 1.0.25, through HEL-WeaponsExt): particles `hel_weapons:bubble_{n,s,p}` (stream bubble / Barrage
  drop, 10 px, 0.7 blocks), `big_{n,s,p}` (Big Bubble, shield + carry shells; 32 px sheet at the bubble's radius),
  `pop_{n,s,p,steam,gold,foam}` (chunks), `mini` (foam: soap marker, lift column, Deep Breath), `spark` (shimmer), and
  entity `hel_weapons:gold_dust` (six 3D gold cubes on two tilted rings, on a carrier that follows the purple bubble).
  Bubbles are billboards re-sent each tick by the server simulation, each copy moving with the bubble's velocity for its
  1-2 tick life (no entity per bubble).
- **Java** (weapons pack): `hel_weapons:fx/narashi_big_{n,s,p}` billboard item_displays (sheen as an animated texture),
  `fx/narashi_gold_dust` (six 3D gold cubes, spun by interpolated transforms), chunk items `fx/narashi_chunk_*` for item
  crumbs (pops). Stream bubbles / foam / sparks = crisp dust in the band colours, sent only to Java players (Bedrock
  players never get the Java particles, and the other way round).
- Caps: Bubble Stream's 32 / player, 160 / server (the spread counts against the server cap); 8 Big Bubbles a server;
  60 Barrage drops; 24 soap markers; shells only on shielded / carried mobs.

## Config (`narashi:` in `plugins/HEL-Weapons/config.yml`; also appended to the dev server's config)
| Key | Default |
|---|---|
| `effects.view-range` | 64 |
| `controls.big-bubble-hold-seconds` / `lift-hold-ms` / `hold-gap-ms` | 1.5 / 250 / 350 |
| `lather.max-stacks` / `stack-interval-ms` / `pop-damage` / `pop-damage-per-stack` / `max-markers` | 3 / 750 / 4 / 2 / 24 |
| `slippery.enabled` / `slowness-level` / `damage-bonus` / `max-extra-damage` | true / 1 / 0.2 / 3 |
| `big-bubble.grow-seconds` / `start-radius` / `max-radius` / `max-hold-seconds` | 1.5 / 0.5 / 1.4 / 8 |
| `big-bubble.float-speed` / `seek-range` / `lifetime-seconds` | 0.12 / 24 / 15 |
| `big-bubble.explosion-radius` / `explosion-damage` / `knockback` | 4.5 / 10 / 0.6 |
| `big-bubble.chain-pop-range` / `chain-pops-per-tick` / `detonate-reach` / `max-server` | 50 / 4 / 4.5 / 8 |
| `feeding.full-at` / `rise-per-feed` / `sink-after-ms` | 24 / 0.12 / 1200 |
| `feeding.spread.min` / `max` / `speed` / `range` | 6 / 24 / 1.0 / 10 |
| `purple.auto-burst-seconds` / `chain-pop` | 6 / true |
| `barrage.drops` / `seconds` / `radius` / `fall-speed` / `damage` / `heal` / `hit-radius` / `max-drops` | 30 / 2.5 / 7 / 0.6 / 3 / 2 / 0.8 / 60 |
| `bloom-pop.enabled` / `per-feed` / `max-per-bubble` / `radius` / `max-depth` | true / 1 / 12 / 1.5 / 12 |
| `bloom-pop.ground` | GRASS_BLOCK, DIRT, COARSE_DIRT, PODZOL, ROOTED_DIRT |
| `bloom-pop.flowers` | POPPY, DANDELION, ORANGE_TULIP, PINK_TULIP, RED_TULIP, ALLIUM, OXEYE_DAISY, CORNFLOWER |
| `shield.enabled` / `per-bubble` / `max` / `seconds` / `no-fall-damage` / `shell-radius` | true / 1.0 / 8 / 6 / true / 1.05 |
| `lift.enabled` / `radius` / `height` / `seconds` / `levitation-level` / `slow-falling-seconds` | true / 1.5 / 8 / 6 / 4 / 6 |
| `deep-breath.enabled` / `radius` / `air-per-second` | true / 8 / 40 |
| `carry.enabled` / `max` / `max-distance` / `villagers` | true / 3 / 24 / true |
| `carry.circle-radius` / `circle-speed` / `bob-height` / `bob-seconds` / `pop-delay-seconds` | 1.5 / 1.0 / 0.25 / 2.5 / 1.0 (since 2026-12-22; `seconds`, `follow-distance`, `turn-degrees-per-second` are no longer read) |
| `carry.trap.enabled` / `stacks` / `seconds` / `cooldown-seconds` / `not-trapped` | true / 3 / 3 / 12 / WITHER, ENDER_DRAGON, WARDEN, ELDER_GUARDIAN |
| `creeper-scare.enabled` / `radius` / `flee-distance` / `flee-speed` | true / 10 / 10 / 1.3 |
| `fire-fizz.enabled` | true |
| `sunset-shimmer.enabled` / `from-time` / `to-time` / `spark-chance` | true / 11800 / 13800 / 0.35 |

Bubble Stream's own block (`bubble-stream:`) is unchanged.

## Shared files touched
- `HELWeapons.java` (registration of every piece; `narashiFeeding()` getter; clears on disable)
- `WeaponCommand.java` (`narashi-test` sub-command + tab completion)
- `fx/BedrockFx.java` (new `particleVarsExcept`)
- `config.yml` (new `narashi:` block after `bubble-stream:`)
- `tools/weapons/port_spike_packs.py` (`narashi_fx`, `narashi_java_fx`, BEDROCK_VERSION 1.0.25, and the 26.3
  `JAVA_MAX_FORMAT = 97` lines - **identical** to the uncommitted 26.3 hunk in the main `Plugin-Source` working tree;
  needed so 26.3 Java clients accept the pack. When dev takes this branch, that uncommitted hunk is already in it.)
- HEL-WeaponsExt `FxMessage.java`, `HelWeaponsExtension.java` (+ test): `gold_dust` entity, particle `except`.
- **Not touched:** `CombatListener`, `WeaponItems`, `ScytheNoMining`, Sweep, the Geyser item mapping, client mods, any
  miriyoku skill.
- Narashi's own: `BubbleStream.java` (controls, hooks, real visuals, spread API).

## Packs + dev server
| File on dev | Before (backup `plugin-backups/narashi-duet-20261211/01-effects-kit/`) | After |
|---|---|---|
| `plugins/HEL-Weapons-0.1.0-SNAPSHOT.jar` | `b07240ef4476` | `30eb2b096d7b` |
| `plugins/Geyser-Spigot/extensions/HEL-WeaponsExt-0.1.0-SNAPSHOT.jar` | `603bf0849e0d` | `95097905e64f` |
| `plugins/Geyser-Spigot/packs/HEL-Weapons.mcpack` | 1.0.24 `c3275d82d271` | **1.0.25** `ddf5e2cf9b79` |
| `plugins/HEL-Weapons/packs/HEL-Weapons-Java.zip` | `096067b4f939` | `b6db7ab10f08` |
| `plugins/HEL-Weapons/config.yml` | `HEL-Weapons-config.before-narashi-block.yml` | `narashi:` block appended (miriyoku's TESTING values untouched) |

Each deploy step has its own backup folder under `plugin-backups/narashi-duet-20261211/`.
**Rollback (server empty):** `python rcon.py stop`, copy the four files + config from `01-effects-kit/` back, start the
server hidden (`Start-Process java ... -WindowStyle Hidden`).

## Decisions Duet made (31)
Anything the kit / Style Guide / Kyle's notes did not pin down. All numbers are in config.
1. Crouch + tap does nothing; only crouch + a hold of 250 ms starts Lift.
2. A "hold" = the hand raised (hold-to-use staff) or a held block hit; taps (also on blocks) never count toward Big Bubble.
3. One floating Big Bubble per player; while it floats, a long hold keeps streaming instead (so she can feed it).
4. Big Bubble grows radius 0.5 -> 1.4 over 1.5 s; held 8 s it goes on its own.
5. It floats at 2.4 b/s toward her aim-help target, else the nearest enemy within 24, else the way she looked.
6. Lifetime 15 s, then it pops at whatever stage it is (so a solo, partly-fed bubble still pays off).
7. After a feed it holds its height 1.2 s, then settles back toward its target (so a fed bubble can still touch an enemy).
8. Explosion 4.5 + bubble radius, 10 damage, enemies only; players caught in it ("anyone who melees it") are pushed, not hurt.
9. "Any player attacks it" = a melee swing reaching it (4.5) or a player's projectile; her own staff taps feed it instead.
10. Chain pop measured from Narashi (from the bubble if she is offline / in another world); ripples out 4 pops a tick.
11. Lather: +1 stack at most every 750 ms (machine-gun hits aren't an instant 3); pop damage 4 / 6 / 8.
12. Slippery: +20% of any player's hit (projectiles too), capped +3 a hit; Slowness I.
13. Feeding: 24 feeds to full (~1.5-2 s of steady fire), +0.12 blocks a feed; a growing bubble can't be fed.
14. Spread: 6 -> 24 bubbles by feed, flattened toward the horizon, 1 b/tick, 10 blocks; spread bubbles never feed.
15. The purple bubble's pop also chain-pops soaped enemies (config `purple.chain-pop`).
16. Barrage: 30 drops over 2.5 s in a 7-block circle, 3 damage / +2 HP; allies = players.
17. Bloom Pop: 1 try a feed, max 12 a bubble, 1.5-block radius; 8 small flowers; ground = grass + dirt family.
18. Bloom Pop places as Narashi through a BlockPlaceEvent (protection can refuse, CoreProtect logs it).
19. Shield: +1 a bubble, max 8, 6 s after the last top-up; she can't shield herself; drawn for everyone but the ally.
20. Lift: at her feet, radius 1.5, 8 high, 6 s, Levitation IV, Slow Falling 6 s; one per player; players only.
21. Deep Breath works while the staff is anywhere in her inventory, radius 8, +40 air a second, her included; only underwater.
22. Carry: animals, water mobs and villagers (config off-switch); max 3, let go beyond 24 (time limit and place behind her: replaced 2026-12-22).
23. Bubble Trap trigger: a hostile with 3 Lather stacks hit again; 3 s; 12 s cooldown a mob; bosses never.
24. Creeper Scare while she carries the staff: radius 10, creepers flee 10 blocks; they also can't target anyone next to her.
25. Fire Fizz only FIRE / SOUL_FIRE blocks; campfires and candles are builds and stay lit.
26. Sunset = world time 11800-13800 (overworld only).
27. Sizes: stream bubble 10 px at 0.7 blocks; Big Bubble one 32 px sheet scaled to its radius (not a re-drawn sheet per size).
28. Sheen moves one band arc every 4 ticks, the same step for all bubbles.
29. Java look: stream bubbles / foam / sparks = crisp dust; pops = item crumbs of a chunk texture (Java's own particle
    life); Big Bubble, shells and gold dust = item_displays.
30. Note bullets in a partly-fed spread: counted only (no note visual until ducky's weapon exists).
31. Added `/hel weapon narashi-test [part|all]` (admin / console) for headless checks at 40 blocks above spawn.

## Known gaps / risks for the test phase
- **Not seen in-game at all.** Looks, sizes, feel, phone readability, Bedrock smoothness of per-tick billboards: Kyle.
- Big Bubble from a hold with the finger resting on a **block** (not sky) may not trigger: Bedrock may report mining, not
  "using", there. Hold on sky / mobs is the tested input path (2026-11-08).
- Java particle lifetimes are the game's own: pop crumbs and dust may linger past the 1/3 s rule. A client-mod version
  could fix it (fabric has uncommitted work from another session, so it was not touched).
- Big Bubble art is one sheet scaled to the size (Style Guide rule 6 prefers more detail at the same pixel size).
- `gold_dust` is a new Bedrock entity through the carrier route (proven for slashes / Pact / crescent, not for this one).
- Self-tests used stand-in mobs for players (shield, lift, fire fizz, deep breath) and an offline owner.
- Threat tags and synergies: not built (no shared system yet). ducky's feed hook is not called by anything.
- Bubble Carry catches animals / villagers in her line of fire (a farm or village in the way gets towed). Off-switch:
  `carry.villagers` / `carry.enabled`.
- Java players without the weapons pack see paper crumbs for pops and a paper item for the Big Bubble.
- Phone performance not measured.

## Round 2 (2026-12-13, Kyle's test notes) - branch `narashi-round2` (on top of `threat-duet`)
Built from the 14 notes Kyle left on the test checklist after playing round 1. Headless: `narashi-test all` 112 OK /
0 FAIL. Pack **1.0.29**. Nothing seen in-game yet.

| Note | Done |
|---|---|
| 1, 5, 6: bubbles not 2D (stream, caught mobs, Big Bubble) | Every bubble is a **3D pixel ball** (`tools/weapons/make_bubble3d.py`): hollow voxel sphere, both faces drawn so the far side shows through, sunset bands by height flowing down, small shine + glint. Small (6 voxels): stream / spread bubbles, rain drops. Big (12): Big Bubble, shield / carry / trap shells. Bedrock: entities `hel_weapons:bubble3d_<n|s|g>` / `orb3d_<n|s|g>` on carriers; Java: `hel_weapons:fx/narashi_mote_*` / `narashi_orb_*`. |
| 2: water droplets from the wand | Each tap sprays droplets from the staff head (Bedrock `hel_weapons:droplet`, Java splash + falling water). |
| 3: hit pops more noticeable | The bubble swells for 2 ticks, then bursts: 12 chunks + 6 foam crumbs (was 5) + a splash, lasting 0.45 s. |
| 4: foam marker more noticeable | Bigger foam bubbles (size 0.26, was 0.15), 5 / 8 / 11 per puff by stack (was 2 / 4 / 6), linger 0.9 s. |
| 7: full feed = golden glittering bubble | The fed bubble turns **gold** (glitter texels blink frame to frame + gold sparks); the gold cubes are gone. |
| 8, 13: Bubble Rain | The gold bubble **stays up** (gentle bob) for the whole rain, drops **arc out of it** to the ground; radius 7 -> **14**, 2.5 -> **5 s**, 30 -> **140** drops, 0.55-0.85 s flights; then it bursts. |
| 9: Java sees the stream bubbles | Yes: the same 3D models (Java used to get dust). |
| 11: Lift 12 blocks + wind / smoke | Height 8 -> **12**; wind streaks spiral up the column (Bedrock `hel_weapons:wind`, Java clouds), steam puffs rise off the base, a breeze sound. |
| 12: Bubble Carry not fixed at her back | A carried mob keeps its place around her and drifts round to her back at **60 degrees a second** (`carry.turn-degrees-per-second`). |
| 14: Sunset Shimmer again | Shimmer uses the warmer `s` palette on the new 3D bubbles; ready to re-check. |

### Decisions Duet made (round 2)
1. **The film is see-through** (one alpha level, ~36%): a 3D bubble needs a film to read as a ball. This breaks the
   Effects Style Guide's "every pixel fully there or not there" rule (still no gradients, blur or glow). **Kyle's call.**
2. Shape = a voxel ball (Minecraft-style pixels in 3D), not a smooth sphere: Java item models only do boxes.
3. Java bubbles turn to face the viewer, so the shine always sits top-left; Bedrock bubbles are fixed (shines on two sides).
4. Bedrock carriers can't change size, so a growing Big Bubble swaps to a new carrier every ~10% of growth (watch for a blink).
5. Bubble Rain: one hit or heal per target per 0.5 s (140 drops would otherwise shred anything); damage / heal per drop unchanged (3 / 2).
6. Carry drift speed 60 degrees a second (a full turn-around takes 3 s).
7. "Smoke" on the lift = rising steam chunks (the crisp style) plus Java's cloud / white smoke particles.
8. Round 1's purple / gold-cube / flat-sprite art stays in the packs, unused (removing it buys nothing).

### Dev server (2026-12-13 10:47)
Backups in `plugin-backups/narashi-round2-20261213/` (HEL-Weapons jar `before`, HEL-WeaponsExt jar, both packs, config).
Deployed: HEL-Weapons `30ae0e6b6870`, Bedrock pack 1.0.29 `aba1d4880b5a`, Java pack `dcd215900af4`, config lines
(barrage / lift / carry) edited in place. Rollback: `rcon.py stop`, copy the five files back, start hidden.

## Round 3 (2026-12-13, Kyle's round 2 notes) - same branch `narashi-round2`
| Note | Done |
|---|---|
| 1: lift bubbles on Java too | Java gets real 3D bubbles rising in the column (one client-animated item_display each, nothing sent per tick). |
| 2: lift holds 7 s, walkable top | Casting = while she keeps crouch + hold (max 20 s): riders rise to 12 and **hover**. She lets go: a **raft** at the top for **7 s** (barrier blocks, ~5 x 5, empty air only) everyone can stand / walk / run / jump on, foam drawn on it; then it's gone and everyone floats down (Slow Falling). Riders within 3 blocks of the top are set onto it when it appears. |
| 3: Sunset Shimmer unnoticeable | Gold glitter: the warm 3D bubbles get blinking gold glitter texels, every stream bubble trails gold sparks (was 35% of them), the Big Bubble gets 8 sparks every 4 ticks (was 3 every 8), sparks bigger on Java. |

Decisions: (1) the raft is **real barrier blocks** (Bedrock walks on blocks reliably; entity floors are shaky through
Geyser). Only air is ever replaced; positions go to `plugins/HEL-Weapons/lift-rafts.yml` BEFORE they are placed and
any listed barrier is turned back to air on the next start (crash safety). (2) 400 ms gap in her hold still counts as
holding. Config `narashi.lift`: `max-cast-seconds` 20, `cast-grace-ms` 400, `hold-seconds` 7, `raft-radius` 2.5.
Headless: `duet-test all` 117 OK / 0 FAIL (raft placed, stood on, removed, Slow Falling).

## Round 4 (2026-12-13, Kyle's round 3 notes)
| Note | Done |
|---|---|
| 1: letting go before the top dropped riders | Letting go no longer ends the lift: everyone still in it keeps rising (at most `finish-seconds` 5) and the raft appears once all are at the top; its 7 s start then. |
| 2: Java lift = bubbles + grey smoke, not magical | Java now gets 5 **white foam** 3D bubbles every 3 ticks (was 2 sunset-coloured), and white sparkles drifting up in place of the grey smoke (Java's cloud swirl stays). |

## Round 5 (2026-12-13)
- Late riders: during the raft, anyone who steps into the column is carried up and set onto the raft (self-check:
  a stand-in entering after the raft is up ends on it).
- Java: no more grey smoke (the steam crumbs are Bedrock-only now, and Java's cloud swirl became white pixels).
- Round 6: Java's lift bubbles leaned toward a nearby viewer who looked up (their rise was a translation inside the
  face-the-viewer transform, so the billboard turned it); they now rise by a client-glided teleport (up stays up).
- Round 7: round 6's long glided teleport blinked on Java ("looks cheap"). Back to the smooth in-transform rise, with the face-the-viewer billboard off for these small foam bubbles (that turn was what leaned them) and a slow spin while rising.

## The staff itself (2026-12-17, Kyle: "out of every weapon the Sunset Bubbler is the one out of style") - pack 1.0.41
It was still the placeholder (a blaze rod on Java, a flat icon on Bedrock). Now `tools/weapons/make_staff3d.py`: the
approved Sunset Seedburst concept (MC 3D Assets/Members/Narashi, 2026-11-06) as a chunky voxel staff in the Hadal Knell
anchor's style, 1 px a voxel in her hand: plum shaft with a gold spiral, gold cap and point; gold flower over magenta
leaves; gold ring with three sun-ray teeth and a plum crescent; a cage lantern with the purple-to-orange sunset glass;
a bead and leaf tassel. 1347 voxels, 427 faces, one 64 px texture. Java: 3D in hand, its front view as the icon
(56 px). Bedrock: an attachable on the hand bone (third person by the same hold; first person a guess until seen).

## Round 2026-12-19 (Kyle's 2 notes) - pack 1.0.46, client mod 0.4.0
| # | Kyle's note | Done |
|---|---|---|
| N1 | Bedrock: staff stuck on her body in third person | The second copy bound to the body (1.0.43, for first person) is gone: one model, held like the Hadal Knell. |
| N2 | Hold it across her body, point it forward to attack | Body clips `staff_idle` / `staff_point` (`make_cleave.py`), chosen by `StaffPose`. |

## Second round 2026-12-19 - pack 1.0.47
| Kyle's note | Done |
|---|---|
| Staff through her head, doesn't follow the arms, invisible in first person | The geometry file said format 1.12.0: Bedrock ignores `binding` there. Now 1.16.0, hand copy + first-person copy on the body. |
| Elevator twice the area, light purple lines | Radius 1.5 -> 2.1, floor 2.5 -> 3.5, `FlowFx.line`. |
| Big Bubble: drops into it, subtle waves on the ground | `FlowFx.gather`, `FlowFx.wave`. |

## Third round 2026-12-19 - pack 1.0.48, client mod 0.4.1
| Kyle's note | Done |
|---|---|
| Hands lower on the staff (his marks) | `STAFF_DOWN` = 6 px. |
| Java view: sneaking bends the legs only | Our clips overwrote vanilla's crouch for the upper body: `CrouchedClipMixin` bends it too (scythe as well). |

## Fourth round 2026-12-19
Hands and sneaking still old in Java view: his client still had mod 0.4.0 (live log: "mod v0.4.0"); both fixes are in 0.4.1.
Both fine on Bedrock.

## 2026-12-22 - Bubble Carry reworked (Narashi's feedback)
| Wanted | Done |
|---|---|
| No time limit | Carried until she pops it, whatever she holds. Set down on logout (`PlayerQuitEvent`), world change, > 24 blocks, plugin stop. |
| Pops by shooting it again | `BubbleRules.freshHit`: a hit catches / pops only when none of hers hit that mob for 1 s; every hit restarts the second, also after a pop. |
| No accidental pops | `BubbleStream.fliesThrough`: with an aim-help target, a floating Big Bubble of hers, or a spread bubble, the ray skips mobs she carries. |
| Circles around her | Radius 1.5, 1 block a second, bob 0.25 / 2.5 s in thirds; `evenSpread` + `easeAngle`; her own movement is added to the velocity, plus 2 ticks of lead for the client. |
| Pushes nobody | Not collidable + scoreboard team `hel_bubble_carry` (collision rule never: a Java client works out its own pushes and only knows the team rule). Undone on release and in `restoreLeftover`; `hel_bubble_carried_nocollide` marks a mob that was not collidable before. |

Only the one carrying a mob can pop it; another staff holder's bubbles fly through it.

## 2026-12-22 - Ride bubble for Bubble Lift (pack 1.0.55)
Her note: while channeling, a white bubble lifts off under her and raises her; she sits on it, flies it like creative
flight, and it only pops when she sneaks to get off. Hadal's level of art.

- `BubbleRide` (flight, keys, getting off) + `fx/RideFx` (looks). Art: `tools/weapons/make_ride3d.py` (`ride_film`,
  `ride_foam`, `ride_beads`; Bedrock entity `ride_bubble`). Config `narashi.lift.ride`.
- She rides from the first tick of the lift if there is room (about 1.6 blocks more than her height), else the old lift. The
  column and raft stay for the team; whoever sits in something is not lifted by a column.
- The seat is a text display: Geyser knows no item displays (so the Anchor Boat's seat cannot carry a Bedrock player).
- Crouch means three things here. The one from channeling counts for nothing until let go (`armed`); after that shorter than
  `tap-ticks` = off, longer = down. The game's own "crouch leaves the seat" is cancelled (`EntityDismountEvent`) and the
  sneaking flag is cleared every tick; the real key comes from `getCurrentInput()`.
- Bedrock: Geyser would still think she crouches after the channel, so its "leave" button would do nothing: the extension
  gets `unsneak`. Looking more than 30 degrees up / down while moving forward climbs / sinks.
- While she channels, `Hooks.lifting` keeps the hold a lift (sitting down ends the crouch, which would make it a Big Bubble).
- Self-test `ride` uses a mob and scripted keys. Not testable without a real player: the seat height, the sitting pose, the
  phone's buttons, the crouch flag handling.

**Round 2, same evening** (her note: at the top the bubble pops at once). Live log: "got off" in the second the hold ended,
twice. A Bedrock client still crouched in a seat keeps asking to leave; the first request after the lift counted as her tap.
Now `unsneak` with `lock` takes her out of crouching when she sits down and locks crouching + leaving (Bedrock input locks)
until she lets go (25 s at most), and after that crouch counts only after 1.5 s without any (`SETTLE_BEDROCK`). The log says why she got
off and how many leftover crouches were ignored. Self-test `ride-bedrock`.

**Round 3, same evening** (sneaking dropped her, then she was back on the bubble; raw text `action.hint.exit...`). Her client
counts as crouched again right after the lock ends, so crouch never went quiet and `SETTLE_BEDROCK` never armed; Geyser's one-tick
crouch for "leave" is invisible on top of a held crouch, and after 1 s Geyser re-seats a client the server still has seated.
Replaced: on Bedrock crouch means nothing on the bubble; `InputTap` sees the client's own `InteractPacket LEAVE_VEHICLE` and calls
`HELWeapons#bedrockLeave` (reflection). Only leaves within 1 s of the lift are ignored. Pack 1.0.56 has the hint text.

## 2026-12-26 - Bedrock jitter and missing run bubbles (pack 1.0.68, mod 0.5.4)
Kyle on live: the staff jitters in every animation on Bedrock, worst on the ride; no bubbles when sprinting.

- `film/pose.py`: the cord's swing (`pend`) flipped from limit to limit when the staff went over the top; `calm` now caps it at
  `SWING` = 15 degrees a tick. `lag` treated 0 -> 360 as "go back": loops now go on (crescent). `check.py swings` looks at every part, 60
  pictures a second, and fails the build above 8 degrees a picture (crescent 10).
- `staff.py`: all part clips are `hold_on_last_frame` with our own clock (`math.mod` for loops), like the scythe's; `v.wl` fades what hangs
  on the staff over 5 ticks, strikes included; a fading short loop can't write its number back any more.
- `RideFx`: Bedrock riders' seat moves with `AnchorBoat.slide` (setPos). A teleport reached the rider twice a tick.
- `StaffMind`: a phone's tap is two bursts 5 ticks apart. "gun" now needs three within 11 ticks.
- `NaraFx.clip`: her own Bedrock screen gets a copy with variant 1, hidden while the camera is within 2.2 blocks (first person: `own.py`).
