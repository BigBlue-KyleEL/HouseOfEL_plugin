# Wind Staff V2 (KyutiCorgi): progress

## State, 2026-12-26
Built and tested on a private server. Branches `kyuti-v2` and `kyuti-v2-client`, **pack 1.0.69 / mod 0.5.5** (1.0.66 and 0.5.2 were never uploaded).
Based on `narashi-leek-v2` + `narashi-leek-v2-client` with the Bubbler fix of 2026-12-26 (1.0.68 / 0.5.4) in it: without that fix Narashi's jitter would come back.
Nothing pushed, published or on live. Bundle: `Live Backups/deploy-bundle/round-20261226-kyuti-v2` (read its README first).
Nobody has seen it on a real Bedrock device.

## How it is made
| File | What |
|---|---|
| `film/` | the approved film's models and scripts, copied |
| `kclips.py` | the film's 24 clips as tables; `_up` = without legs, for walking, jumping, swimming |
| `kstaff.py` | Bedrock's held staff, both views, and the body clips. Its clock is our own, like the scythe's (never `loop` + own clock: that jittered on Narashi's) |
| `ktape.py`, `kfx.py` | the effects. "Shot" = plays once, "rig" (`Stay`) = stays until told. `HERS` = also on her own screen, hidden in first person |
| `kjava.py`, `kjballs.py`, `kjfx.py` | the same for the Java pack: one model per tick for shots, parts for rigs |
| `kbuild.py` | all of it, called by `port_spike_packs.py`; kept in `build/weapons-packs/kyuti-v2.pickle` |
| `kcheck.py` | against the film: body, staff, her view; the link from body to staff; feathers may move 8 degrees a picture at most |
| `klook.py`, `kfxlook.py`, `ktry.py` | draw the finished files offline, to lay next to the film |

After any change to a clip: also `python -B kjava.py` (writes the client mod's own copy, `kyuti_clips.bin`) and build the mod anew; the pack build does not do that.

Plugin: `WindMind` (which clip, no server needed), `WindPose` (sends it), `KyutiFx` + `KyutiDisplays` (effects, Bedrock / Java), `WindCarry` (moves the
enemies), `KyutiWhirl`, `KyutiEye` and the others, `KyutiShow`. Mod: `WindAnim`.

- `/hel weapon kyuti-show <player> <part|all>`: gusts, breeze, clearing-wind, whirl, pinwheel-post, eye, shepherd, sniffer, garden, kite; `clip:<name>`, `fx:<name>`.
- `/hel weapon kyuti-test all` (needs `debug.self-tests: true`; live has it off).
- An effect's number is `KyutiRules.aim(pitch, yaw)`; `breath` and `digwind`: 0 = runs, 1 = fades; a million on top = the one on her own Bedrock screen.

## Carrying enemies (`WindCarry`)
- Its free-space test takes the mob's whole body. With 0.05 less, the game lets a mob that touches a wall be pushed right through it: the wind's own damage
  knocked a husk 0.4 blocks into the wall. That is also why nothing knocks it back while it is carried.
- Let go on death, quit, item switch, world change, server stop; the next fall does no harm. A mob a crash left hanging is freed when its chunk loads.
- They ride upright. Leaning and flailing: `Animate` in HEL-WeaponsExt also finds mobs, so a clip can be SENT to one, but only mobs built like a player
  (zombie, husk, skeleton) have the bones for it, and nobody has tried it in the game. Java cannot do it without the client mod.
