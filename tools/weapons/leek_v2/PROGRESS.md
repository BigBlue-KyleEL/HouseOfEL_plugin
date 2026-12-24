# Leek V2 (Electric Angel's Blessing): progress

## State, 2026-12-24
**No skill is built yet.** Done: both worktrees, source files copied to `source/`, code read. No game code, pack, client mod or server changed.
- `ducky-v2` from `scythe-v2` 881885c; `ducky-v2-client` from `scythe-v2-client` 36d8b06.
- **Numbers: pack 1.0.61, client mod 0.4.5.** 1.0.60 / 0.4.4 went to the Hadal Knell animations (branches `hadal-moves`,
  `fabric-hadal-moves`, same starting commits as ours, worked on in parallel by another session, 2026-12-24).
  Whichever goes live second merges the other branch in first and takes numbers above it.
- Spec and films: `MC 3D Assets/Members/WastedVirus/Leek Animations V2` (read only). Looked at so far: overview sheets of
  films 1 and 2 (a frame every 2 s). Films 3-7 and the hologram test: not yet.
- `source/`: all .bbmodel files, `chop_path.csv`, `chop_wobble.csv` (the two Chop CSVs, renamed).

## Read in the code (nothing here was run)
- **Return during the Chop:** `AllMightChop.onHurt` (LOWEST) counts the killing hit, then `ReturnTo39.onDamage` (HIGHEST) cancels it
  and teleports him. Nothing tells AllMightChop, so stance / swing goes on at the new place. The cooldown is only set on the
  impact tick, so ending it earlier spends none. Reproduce first, then fix (hook from ReturnTo39 to an `AllMightChop.cancel`).
- `DuckyLeek` swaps the form when the channel ends: `channel-seconds` 2.0 (code default) = tick 40, the film's flash. Check the servers' config.
- The base item is AMETHYST_SHARD; DUCKY-DUET-BUILD.md still says stick in places.
- Body clips have three senders: `ThirdPerson` (scythe only), `HadalClip`, `StaffPose`. The leek needs its own, and must
  not be cut by their "off".
- Java clips go over `houseofel:weapon` op 1. For the leek: own prefix plus an own channel, like `ClientChannel.SCYTHE_V2`,
  so older mods get nothing they can't play.
- `ScytheV2.look` (head follows the view) and `upright` test for the `v2_` prefix: the leek's clips need the same.
- `FxGlow` is cutout at 0.1. The hologram needs its own blending pipeline, depth first; Iris program ENTITIES, not EMISSIVE_ENTITIES.
- Bedrock: every new entity id must be in HEL-WeaponsExt's `FxMessage.ENTITIES`. Reuse `core.Entity`, `rig.Rig`, `java_bake`.
- Old look to remove, not run beside the new one: `DuckyFx` (Aura, bolts, BedrockLeek), `DuckyAura`, the placeholder leek in
  `port_spike_packs.py` (`ducky_fx`, `ducky3d_fx`, `leek_giant_fx`).

## Next
Build order as in Kyle's prompt: 1 carry (leek, Quaver, hologram), 2 mode switch, 3 Note Bullets + jetpack + wall push,
4 Sonic Speed, 5 Chop, 6 Return, 7 Pearl + Encore. Then dev tests, docs, Daily Summary, deploy bundle.
The dev server was up at the start of this session (scythe V2 build): check that nobody uses it before a restart.
