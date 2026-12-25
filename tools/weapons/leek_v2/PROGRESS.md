# Leek V2 (Electric Angel's Blessing): progress

## State, 2026-12-24
**Skills 1-5 are built on both platforms**: carry (both modes, Quaver, hologram), mode switch, Note Bullets + jetpack + wall push,
Sonic Speed, All Might Chop with Kyle's decisions 5 and 6. Branches `ducky-v2` and `ducky-v2-client`. Nothing pushed, nothing on live.
**Not built:** skill 6's own look (Return; only "it ends the Chop" is in), 7 (Leek Pearl, Encore), DUCKY-DUET-BUILD.md, Daily Summary, bundle.

**Merged 2026-12-25 (Kyle's go):** `hadal-ride` and `fabric-hadal-ride` (= live, 1.0.62 / 0.4.6) are in. Now **pack 1.0.64 / mod 0.4.8**;
1.0.63 / 0.4.7 are Narashi's Sunset Bubbler V2, not live yet. If the Bubbler goes live first, the leek must contain it as well.
Everything builds, the unit tests pass. **The merged version has not run on a server or in a game yet.**

**Next, in this order:**
1. Whip-back at the end of clips (found 2026-12-25, not fixed; the scythe had it on live). `sonic_flip` ends a whole turn on (torso 384 degrees, the
   next clip starts at 24), so the blend turns him back all the way; the arms of the hops, `sonic_stop`, `chop_stance` and `chop_swing` do it in part.
   Fix in `client_data.body_clip`: at the very end change to the other spelling of the same turn (minus 360, or x+180 / 180-y / z+180) that lies
   next to the following clip's first key; hop ends then equal the next hop's start exactly. `held.body` (Bedrock) builds its angles the same way:
   check and fix there too. See `scythe_v2/body.py turns` and `scythe_build.py back`.
2. Recheck skills 1-5 and the other weapons on the merged build. New meeting points: a friend on the Hadal chain who holds the leek
   (`HadalClip.skill`, quiet `ducky_` clips), sneaking and head turn with Entity Model Features (`FinishedPose` covers the leek now).
3. Skill 6, then skill 7, each looked at against its film first.

The Hadal session got a scripted Bedrock client to join a private test server (its `docs/HADAL-DUET-BUILD.md`): try it for the leek.

## How it is made
| File | What |
|---|---|
| `source/` | approved models and film scripts, copied |
| `clips.py` | the film's clips as tables: body, leek, Quaver. Checked against the approved .bbmodel files |
| `held.py` | Bedrock's held item: both forms, Quaver, hologram, body clips; `layer()` = a hit on top of the stance |
| `client_data.py <mod folder>` | body clips and tracks for the Java client mod |
| `fx_aura / fx_switch / fx_note / fx_sonic / fx_chop.py` | the effects; `leek_build.py` puts them in the Bedrock pack, `leek_java.py` in the Java pack |
| `leek_hand.py` | the plain items for Java players without the mod |
| `chop_path.txt` (plugin resource) | the giant leek's path, written by `fx_chop.table()` from the film's solver, checked against Kyle's CSV |

Plugin: `LeekPose` (which clip), `LeekFx` (effects), `LeekPlain` (without the mod), `NoteLook`, `SonicLook`, `ChopLook` + `ChopPath` + `ChopBlocks`.
Mod: `LeekV2` (state, clips, hologram strength), `LeekArt`, `LeekDraw`. Build all packs: `python tools/weapons/port_spike_packs.py` (about 2-4 min).

- Commands: `/hel weapon leek-show <player> <part>` (to-aura, to-leek, tap, solo, jet, sonic, chop, chop-early, chop-cut).
  `duet-test all`, and by name `duet-test chop-return` (needs `/heltest spawn 3`).
- Config `ducky.chop.leek`: `hands` (default) or `fixed`. Look only.

## The Chop
- Java displays need a tick to glide, so `ChopLook` tells them the next tick's place. The impact is on tick 19 on both.
- While the giant leek is up, his own leek, Quaver and the hologram are gone. Quaver rides on the tip, is thrown off at the impact and lands on his head.
- His camera comes back on `ChopSwing.END + 1`. Two ticks earlier he saw both leeks.
- Ground blocks that jump take their light from the block above; inside the ground they are black.
- Mode switch during the Chop: the switch keeps its rules, but he goes on holding the giant leek until it flips.
- Return: `ReturnTo39.before` -> `AllMightChop.cancel`. The old fault (rooted after the teleport, the killing hit counted, slam at the new place) was
  reproduced first: "took 66 in the stance". A slam that has landed keeps its cooldown, an earlier one spends none.

## Checked, on a private test server with a hidden real Java client (not the shared dev server)
- All skills in his own view and for onlookers; armour, helmet, worn elytra, invisible, horse, off hand, sneaking, swimming, gliding; without the mod.
- Sodium alone, and Iris with Complementary Reimagined: carry, switch, hologram and Chop.
- Chop: full, early release, broken off, both settings. Return in the stance, before the slam and after it (self-check `chop-return`).
- Letting go of the Chop: death, quit, item switch (it slams, as before), dropping the leek in the stance and in the swing, Nether, mode switch.
- Return in the middle of a mode switch and of Sonic Speed: nothing left (his speed fades by its own rule, 4 s after the last landing).
- Server stop in mid-Chop. It used to end `onDisable` with an error ("Plugin must be enabled to send messages"), so everything after it was
  skipped, `kyuti.saveAll` and the Umbra save too. The old code has the same line, so live has it until this goes out. Fixed in `ClientChannel.tell`.
- Unit tests pass in both builds. `duet-test all` + `chop-return`: 235 OK; 16 Hadal parts could not run (no Citizens there).
- Tick cost: six Chops at once 2.2 ms on average, worst tick 31 ms (161 ms the very first time after a start); one Chop, worst tick 2 ms.
- Geyser 2.12.2-b1333 loads the extension: 216 entities, 58 the leek's. **No Bedrock client has shown any of it.** It was drawn with `scythe_v2/view.py`.

## Load on Bedrock (faces; the scythe V2's worst moment is 1264)
- Chop: effects at most about 665 at once. The giant leek and Quaver (about 1490) stand in for the held ones, which are hidden.
- Mode switch flash: 1131 for him, 1422 for onlookers, wings 99 more. Over the scythe's for a moment; confetti for onlookers is already halved.
- Sound barrier: boom3 1023 + barrier 516 on one landing, once per run.

## Open
- The hit on top of the stance runs under a second animation controller on Bedrock: not proven there. If it fails, only his body misses the jolt.
- Bedrock's own camera stays where he has it; a third-person camera through Geyser would be possible (suggestion).
- Without the mod: no hologram (as an item the game draws it solid, seen in game) and no body clips in the Chop, so his arms hang.
- `leek-show sonic` now and then skips the brake (teleports, not steps). In real running it played 3 of 3.
- Not tested: Return during Note Bullets, a stop in mid-skill other than the Chop, several real players at once.
- The servers' `channel-seconds` must be 2.0 (tick 40 = the flash). Check live's config.
- Base item is AMETHYST_SHARD; DUCKY-DUET-BUILD.md still says stick in places.
- `Encore.stun-ticks` defaults to 39, notes say 117. A server stop during its stun may leave mobs without their mind.
