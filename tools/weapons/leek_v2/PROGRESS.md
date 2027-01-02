# Leek V2 (Electric Angel's Blessing): progress

## State, 2026-12-25
**All seven skills are built on both platforms**, plus Kyle's decisions 1-6. Branches `ducky-v2` and `ducky-v2-client`, **pack 1.0.64 / mod 0.4.8**.
Nothing pushed, nothing published, nothing on live. Bundle: `Live Backups/deploy-bundle/round-20261225-leek-v2` (read its README first).
`hadal-ride` + `fabric-hadal-ride` (= live, 1.0.62 / 0.4.6) are merged in with Kyle's go.

**Not in here:** Narashi's Sunset Bubbler V2 (`narashi-v2`, 1.0.63 / 0.4.7). Whichever of the two goes to live second must contain the first.

## How it is made
| File | What |
|---|---|
| `source/` | approved models and film scripts, copied |
| `clips.py` | the film's clips as tables: body, leek, Quaver. Checked against the approved .bbmodel files |
| `held.py` | Bedrock's held item: both forms, Quaver, hologram, body clips; `layer()` = a hit on top of the stance |
| `client_data.py <mod folder>` | body clips and tracks for the Java client mod |
| `fx_aura / fx_switch / fx_note / fx_sonic / fx_chop / fx_return / fx_encore.py` | the effects; `leek_build.py` puts them in the Bedrock pack, `leek_java.py` in the Java pack |
| `look.py <leek-v2.pickle> <png> <cols> [--cam= --fx=effect@tick] clip:tick[:f]` | draws the finished Bedrock files offline, to lay next to the film |
| `leek_hand.py` | the plain items for Java players without the mod |
| `chop_path.txt` (plugin resource) | the giant leek's path, written by `fx_chop.table()` from the film's solver, checked against Kyle's CSV |

Plugin: `LeekPose` (which clip), `LeekFx` (effects), `LeekPlain` (without the mod), `NoteLook`, `SonicLook`, `ChopLook` + `ChopPath` + `ChopBlocks`,
`ReturnLook` + `EchoPath` (where he really walked), `PearlLook`, `EncoreLook`.
Mod: `LeekV2` (state, clips, hologram strength), `LeekArt`, `LeekDraw`. Build all packs: `python tools/weapons/port_spike_packs.py` (about 2-4 min).

- Commands: `/hel weapon leek-show <player> <part>` (to-aura, to-leek, tap, solo, jet, sonic, chop, chop-early, chop-cut, return, pearl, encore).
  `duet-test all`, and by name `duet-test chop-return` and `leek-looks` (need `/heltest spawn 3`).
  Don't start the next by-name check on "done": `hadal-land` reports about 5 s later, and `hadal-bell` fails ("24 blocks to 90") if it runs into it.
- Config `ducky.chop.leek`: `hands` (default) or `fixed`. Look only.

## The Chop
- Java displays need a tick to glide, so `ChopLook` tells them the next tick's place. The impact is on tick 19 on both.
- While the giant leek is up, his own leek, Quaver and the hologram are gone. Quaver rides on the tip, is thrown off at the impact and lands on his head.
- His camera comes back on `ChopSwing.END + 1`. Two ticks earlier he saw both leeks.
- Ground blocks that jump take their light from the block above; inside the ground they are black.
- Mode switch during the Chop: the switch keeps its rules, but he goes on holding the giant leek until it flips.
- Return: `ReturnTo39.before` -> `AllMightChop.cancel`. The old fault (rooted after the teleport, the killing hit counted, slam at the new place) was
  reproduced first: "took 66 in the stance". A slam that has landed keeps its cooldown, an earlier one spends none.

## Return, Pearl, Encore
- **Return:** the echo runs back along his real last 80 ticks (`EchoPath`), stops at teleports; if he stood still there is one copy beside him.
  The echo is a plain player shape in five flat colours on both platforms, not his skin. Quaver comes back at tick 30.
- **Pearl:** the real pearl is hidden, a javelin leek with Quaver flies in its place. He sees it himself only once it is 2.2 blocks away, and the
  lightning beside it from 6 blocks on, so nothing covers his aim. Without the mod the leek item stays in the hand while the copy flies.
- **Encore:** 37 and 38 count up over him, 39 stands over the stage. At most 12 frozen mobs get a pause sign. If he is still firing the poses wait up to
  10 ticks for him to let go; if he goes on firing there are none (the next shot would cut them off).
- Numbers turn to each viewer (`LeekFx.number`), otherwise people behind him read them mirrored.
- Both clips and the item end by themselves on death, quit, item switch, drop, world change and mode switch.

## Checked, on a private test server with a hidden real Java client (not the shared dev server)
- All skills in his own view and for onlookers; armour, helmet, worn elytra, invisible, horse, off hand, sneaking, swimming, gliding; without the mod.
- Sodium alone, and Iris with Complementary Reimagined: carry, switch, hologram and Chop.
- Chop: full, early release, broken off, both settings. Return in the stance, before the slam and after it (self-check `chop-return`).
- Letting go of the Chop: death, quit, item switch (it slams, as before), dropping the leek in the stance and in the swing, Nether, mode switch.
- Return in the middle of a mode switch and of Sonic Speed: nothing left (his speed fades by its own rule, 4 s after the last landing).
- Server stop in mid-Chop. It used to end `onDisable` with an error ("Plugin must be enabled to send messages"), so everything after it was
  skipped, `kyuti.saveAll` and the Umbra save too. The old code has the same line, so live has it until this goes out. Fixed in `ClientChannel.tell`.
- Skills 6 and 7: for onlookers, in his own view, and without the mod; a real killing hit after running, a real throw, a real 39-hit streak (held and tapped).
- Letting go of the pearl in flight: item switch, item gone, death, Nether, mode switch: nothing left. Server stop during Return + pearl + Encore: clean.
- Merged build: Entity Model Features + Fresh Animations + its player pack, in armour: standing, sneaking, looking aside, firing, Aura Mode, Return.
  A friend with the leek on the Hadal chain, also playing there. The flip runs into the next hop without turning back (the whip-back fix).
- An old leek (item model of live) turns into the new one within 1.6 s in the hand.
- Unit tests: 151 + 12. `duet-test all` 255 OK, 0 FAIL; by name chop-return 23, leek-looks 10, all hadal-*, krakens-maw and all scythe-* 0 FAIL,
  with someone holding the leek.
- Tick cost of six at once: Return 2.9 ms on average (99% under 12), Pearl 2.6 (15), Encore 2.0 (6); empty server 2.5.
- Tick cost: six Chops at once 2.2 ms on average, worst tick 31 ms (161 ms the very first time after a start); one Chop, worst tick 2 ms.
- Geyser 2.12.2-b1333 loads the extension: 234 entities, 76 the leek's. **No Bedrock client has shown any of it.** It was drawn with `scythe_v2/view.py`.

## Load on Bedrock (faces; the scythe V2's worst moment is 1264)
- Chop: effects at most about 665 at once. The giant leek and Quaver (about 1490) stand in for the held ones, which are hidden.
- Mode switch flash: 1131 for him, 1422 for onlookers, wings 99 more. Over the scythe's for a moment; confetti for onlookers is already halved.
- Return: 536 for onlookers, 331 for him; at the place of death at most about 1050 for a moment. Pearl 1317, but the held leek and Quaver (about 1490)
  are hidden meanwhile. Landing 193. Encore 354, plus 16 for each frozen mob.
- Sound barrier: boom3 1023 + barrier 516 on one landing, once per run.

## Open
- The hit on top of the stance runs under a second animation controller on Bedrock: not proven there. If it fails, only his body misses the jolt.
- Bedrock's own camera stays where he has it; a third-person camera through Geyser would be possible (suggestion).
- Without the mod: no hologram (as an item the game draws it solid, seen in game) and no body clips in the Chop, so his arms hang.
- `leek-show sonic` on a test player cuts the hops short (it counts as standing on the ground). In real running all hops, flip and brake play.
- Not tested: any Bedrock client, several real players at once. (Return during Note Bullets can't happen: one needs Aura Mode, the other Leek Mode.)
- `channel-seconds` must be 2.0 (tick 40 = the flash). Live has 2.0, and `stun-ticks` 117.
- Suggestion, not built: a server stop during the Encore's stun may leave those mobs without their mind for good (`setAware(false)` is saved).

# ducky's feedback, round 1 (2027-01-01, branch `ducky-feedback-1` from e725c5a, packs 1.0.73, client mod unchanged 0.5.8)
- **Return to 39 s Ago ends in Leek Mode** (`DuckyLeek.backInLeek`, called by `ReturnTo39` only after a return really happened): every Aura leek he
  carries, normal switch cooldown, a channelled switch is off, the last switch's flash and wings end, mode listeners run. No sound or text of its own.
  A right button still held from before does nothing until he lets go (`engine/Grip`): in Leek Mode it would fire at once.
- **Boom for a Chop held to the end** (`AllMightChop.boom`, config `ducky.chop.boom`): `make_chop_boom.py` -> `sounds/chop_boom.ogg`, 1.9 s, main body
  35-65 Hz, a second one 90-155 Hz. Each player within `effects.view-range` gets it at his own ear. **Java hears with the camera**, and our mod pulls
  that 8 to 14 blocks back here; so the file is stereo (the game does not fade stereo with distance). On Bedrock `is3D: false`, name `hel_weapons.chop_boom`.
- Found on the way: the crash sounds of the slam reach 16 blocks, the camera is 17.3 from the impact in the open. So with our mod the one who chops hears
  none of them, except with a wall behind him. Not changed in this round.
- **New words** on the item; the old line (only exactly that one) is replaced in the inventory within a second, `WeaponItems.replaceTagline`.
- **The heave back has its own sound** (Kyle heard Hadal's anchor in it: both had `entity.iron_golem.attack` at pitch 0.5): `entity.ender_dragon.flap` 0.8 / 0.5 and
  `block.sweet_berry_bush.break` 0.6 / 0.6, on every Chop; the cloth stays. Recorded with a wall behind him: louder than the golem was, still well under the come-down and the slam.
- Checks: unit tests, `leek-return`, `chop-boom`, `leek-words`, `chop-return`; hidden real Java client with its sound recorded: the boom is equally loud
  (0.98 to 1.01) in the open, with the back to a wall and from a friend 47 blocks away. **Not proven on any Bedrock client**, nobody has heard it in game.

# ducky's feedback, round 2, part A: rocket flight (2027-01-02, branch `ducky-feedback-2` from b7eff07, packs 1.0.73 and client mod 0.5.8 unchanged)
- **Why firing down stopped him:** `getVelocity` on a player is only what knockback left over, never what he walks; `setVelocity` then replaces what he has.
  Measured: sprint 0.28 blocks a tick -> 0.05. Now 0.25 to 0.31 (ping 0 to 200 ms, Java and Bedrock).
- **`LeekFlight`** (Bukkit side), **`engine/Rocket`** (physics, cap, aim; pure), **`engine/Track`** (Bedrock's speed; pure), **`fx/Shove`** (reflection).
  Java gets an explosion packet with only a knockback: his game ADDS it (a third per tick, so it is even). Bedrock knows only "this is your speed now"
  (Geyser turns the packet into one too, with a bang), so it gets the sum once a shot.
- **Never work out Bedrock's speed from the ping alone.** One tick off and a whole shot is missing from every sum: the same 100 ms gave 47 blocks a second in one
  flight and 35 in the next. `Track` keeps the speed he should have per tick, finds the tick his reported step fits, and carries only the difference over.
- Aim within 15 degrees of straight down is pure lift (else the few degrees cancel his running), from 60 degrees up exactly opposite to the aim.
- **Cap:** level elytra with rockets all the time = 33.65 blocks a second on our server (26.3); times 1.39 = 46.8. While gliding 33.65, walls hurt there.
- Ground as before: the lift of the first shot and the push at a wall are the old numbers (compared with the live jar). New: higher up the lift adds up, too.
- **A landing that hurts** makes the game send him "your speed is 0": from full flight he stood still in one tick. That one message is taken back (`Shove.untold`);
  cancelling its event alone is not enough, the game asks again every tick.
- Checks with the hidden Java client and a screenless Bedrock client (real Geyser): cap 2.34 blocks a tick on both, 0 / 100 / 200 ms (Java 2.13 to 2.34 at 100 ms);
  full braking takes about 0.7 s; soft landing slides 6 to 8 blocks, hard one 2, elytra 5. Real terrain with live's view distance: 900 blocks of NEW land at the cap,
  never less than 152 blocks loaded ahead, no "moved too quickly/wrongly", tick 4 to 15 ms. Walls: he stops and slides along, never stuck.
  Broken off by letting go, item switch, mode switch, death, log-off, server stop: no push after it.
- Safe spot for Return to 39 s Ago is saved at the switch to Aura and when he logs in with an Aura leek (`aura-spot`).
- The Chop's four crash sounds: louder copy only for the owner with our mod (his ear is 17.2 blocks away, they reach 35 and 70); others get the old loudness.
- `wind-bell` and `hadal-brawl` counted every creature in reach. The test strips are used in turn, so strays from earlier parts got counted (6 or 7 or 11 instead of
  5). Both now look at their own five. The second half of `wind-bell` (two husks on the chain) failed once in the same way right after the big block, 3 of 3 alone;
  it now says who is missing or too many. The one miss of round 1 was never seen again, so its cause is not proven.
  `hadal-pull` once dragged 1.96 instead of 3 blocks with 59 parts running at once; alone 4 of 4 right.
- **Push at a wall on the ground** is sent as "this is your speed now" like before (adding it up made it weaker for a walking player); compared with the live jar
  shot for shot: he ends 1.9 instead of 2.3 blocks back standing, 1.6 instead of 1.5 walking. Higher up the lift now adds up (4 shots: 27 instead of 12 blocks).
- **When his game freezes** (no step for 10 ticks in the air) the pushes stop, else they all land at once. Stalled for 0.4, 0.8 and 1.5 s on purpose: never over
  the cap. On a PC busy with other things single ticks came out at up to 2.87 blocks a tick; the one caught with a clock (`clock.sh`) came right after a 313 ms freeze.
- **Hadal's chain:** who crouches by it and fires with the left button in the air is not pushed (`HadalTeam.holdsOn`), else his own shots tear him off. Test `leek-chain`.
  Notes still feed the Big Bubble (`note-bullets`); KyutiCorgi's Eye only moves mobs.
- The test bot has to answer Geyser's NetworkStackLatency packets, or the server waits for its teleport for ever and knows none of its steps.

## Part B, stance and guard: animations drawn, waiting for approval (2027-01-02)
Only films so far: nothing is in the packs, the plugin or the mod. STOP until Kyle and ducky approve the look.
- `film/s8.py` has all poses, clips (third and first person) and the two films; `film/film8.py <folder> 12` renders both (`JOBS=4`), `film8.py <folder> s <film> <cols> seg:tick,...` gives stills.
  Run with Python 3.12 (numba). `film/raster.py` replaces the compiled renderer that is missing on this PC and has to be imported first.
- Java with our mod bends the knees (legs come from the mod). Bedrock has one-piece legs: narrower stance, upper body sinks into the legs. First person is the same on both.
  Java without the mod: vanilla crouch for the body.
- When building it in: new clips go LAST in `clips.py` (`LATE`), knees into `weapon-legs*.json`.
- **Legs, version 2** (Kyle 2027-01-02: version 1 "looks crabby", with three samurai photos): long and uneven. Front knee softly bent (about 40 degrees) over a flat foot, back leg nearly straight, hips at 9.5 of 12,
  knees point ahead (`kr`) and out to the left (`kl`), never backwards. `solve8` lowers the hips as far as the longer leg asks.
- This needs an ankle on Java: the lowest 3 units (the shoe) stay level under a slanted shin. Our mod has to learn it (`BentShape.draw` already has every corner; not built, not tested).
  Bedrock: one piece, so the soles tilt with the leg there (about 20 degrees in the stance).
- **Stance, version 3** (Kyle 2027-01-02): Java takes the exact stance of Bedrock (`rg=1`: straight legs, narrower, their tops go up into the body) and the upper body comes back (neck 2.3 units; `lean` 8.5, `side` -6), on both.
  Knees only bend while a foot is lifted and in the lunge of the slash-throw. Soles stay level on Java (still needs the ankle in our mod), tilted on Bedrock.
- **Stance, version 4** (Kyle 2027-01-02, "make the feet completely straight too"): no ankle any more. Shin and shoe are one piece, the leg is straight whenever the foot stands (same as Bedrock), the knee only gives while a foot is in the air.
  The sole stands on its edge like any leg in the game (17 to 24 degrees in the stance). The deep lunge of the throw is gone. Our mod needs NO ankle: thigh + shin of `weapon-legs*.json` is enough.

## Part B, stance and guard: BUILT IN (packs 1.0.74, mod 0.5.9), ON LIVE since 2027-01-02 20:38
- Look approved by Kyle (version 4). 23 new clips (ids 39 to 61). Never name a clip X + "_up": that is the legless twin of X (`guard_up` was one, now `guard_in`); `held.py` and `client_data.py` stop on it.
- `engine/LeekLow` (down, in, out), `LeekPose.low/free/flat`: no stance while swimming, gliding, sitting in something, climbing or holding on to Hadal's chain. The shot behind him still fires there, without the body clip.
- Shift + left: `NoteBullets.behind`, same flight rules and cap as part A. Shift + right: today's Leek Pearl from the hip, plus a slide of about 0.7 blocks (`leek-pearl.step`).
- `LeekGuard`: our mod sends the held button (`houseofel:leek_guard`), else one click = 20 ticks. Stops what a shield stops, after 5 ticks, 90 degrees to either side; axes 5 s out, Warden too.
  Damage is cancelled at LOW, before Return to 39 s Ago (HIGHEST) sees it. `walk-speed` 0.7, not a shield's 0.2: every slowing zooms his view.
- `leek_ward`: the shimmer for everyone whose game cannot show the guard (no mod, or 0.5.8). His own sits just over his hotbar; at the first height (9) he could not see it.
- With mod 0.5.8 the server picks clips that one knows (`ClientChannel.beforeGuard`).
- Our renderer shows him upright during these clips (`LeekV2.upright`), so Java needs no own crouch handling.
- Self-tests `leek-stance`, `leek-guard`. They need difficulty above peaceful (else no blow hurts) and only one test at a time: `D:\leek-test\t.sh <names>`.
- Rig scripts: `brk.sh 1|2|3` (broken off), `off.sh <guard|low|stance|flight> [server]` (log-off, server stop), `misc.sh` (chest, water, elytra, vindicator), `nomod.sh`, `bed/g1.txt`, `bed/g2.txt` (Bedrock).
