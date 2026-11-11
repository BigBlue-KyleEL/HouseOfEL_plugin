# HEL-Quests: Phase 2A/B/C report (first slice)

Date: 2026-11-11 · Branch: `dev` · Commit: `8f7d203` (not pushed)

## What was built

A new Gradle module, **HEL-Quests**. It is a thin end-to-end slice: one NPC, one quest, on Java and Bedrock.
No Denizen, no Skript, no LLM.

- **Quests are data files.** Each `.yml` in `plugins/HEL-Quests/quests/` is one quest. It holds an id, a giver key,
  dialogue lines, accept/decline labels and replies, ordered steps, completion lines, rewards and an
  "already done" line. There are two step types: `deliver` (bring N of an item to the giver; the items are taken on
  turn-in) and `talk` (come back and talk).
- **Sample quest `first_errand`.** Talk to the NPC, accept, bring 3 oak logs back, get 1 diamond. It is copied out on
  first start only, so if you delete it later it stays deleted.
- **NPC binding.** In `plugins/HEL-Quests/config.yml`, under `givers:`, each giver key maps to a Citizens NPC id.
  `errand_giver` ships as `-1` (not bound).
- **Dialogue.** Right-clicking a bound NPC opens a native Paper Dialog for Java players and a Floodgate form for
  Bedrock players. This is the same split as HEL-Builder's JavaJobDialog / BedrockJobForm, and it uses HEL-Core's
  UI-path check. Styling is plain.
- **Per-player state.** Each UUID gets its own file, `plugins/HEL-Quests/players/<uuid>.yml`. A quest is not started,
  active (with its current step), completed, or reward claimed. The file is written on every change, using a temp file
  and a rename. Floodgate UUIDs work like any other UUID.
- **Reward exactly once.** "Reward claimed" is saved to disk *before* the items are given. If the save fails, nothing
  is given. A stale Accept button, talking again, or a restart cannot pay out twice. If the inventory is full, the
  reward drops at the player's feet. Talking to the NPC after finishing shows the short "already done" line.
- **Damaged save files are refused, not wiped.** Treating a damaged file as empty would let a player redo the quest.
  Instead, that player gets "quests are paused, tell an admin", and the server log names the file.
- **Commands** (permission `houseofel.quests.admin`, default false; console always allowed):
  - `/hel quest reload` reloads config and quest files, and lists any rejected files with the reason.
  - `/hel quest status <player>` shows each quest's state. It takes an online name, a known name, or a UUID.
    Bedrock names usually start with `.`.
  - `/hel quest reset <player> <quest>` puts the quest back to not started, for testing.
- **Bad quest files** are rejected with a message that names the file and the field, for example
  `bad.yml: 'steps[0].item' = 'oak_lgo' is not a Minecraft item`. The other quests still load.

Other modules were not changed. The only shared edits are adding `HEL-Quests` to `settings.gradle.kts` and adding one
line about it to `CLAUDE.md`.

## Tests

There are 23 unit tests in HEL-Quests, and all pass:
- **Step progression:** steps run in order, nothing is taken while the player is short, exactly the right amount is
  taken, and progress survives a restart between steps.
- **Save/load:** state survives a restart and a relog, Floodgate UUIDs work, reset works, and damaged or unknown-status
  files are refused and left untouched.
- **No double reward:** repeated talks, a stale accept, a restart, and the "completed but unpaid" recovery case all pay
  out once.
- **Bad quest files:** missing id, unknown item, non-item block, bad amount, unknown step type, empty steps, bad id,
  broken YAML, and a duplicate id across files. Each one gives a clear error, and the good files still load.

The full root build (`gradlew build`, with all tests rerun) passes for every module.

## Deployed

`HEL-Quests-0.1.0-SNAPSHOT.jar` was copied to `Local Dev Server 26.1.2\plugins`. The server was off and nobody was
connected, so it was booted. The log shows `HEL-Quests enabled with 1 quest(s)` and the expected warning that
`errand_giver` is not bound yet. Nothing has been tested in-game yet.

## In-game test checklist

**Setup (once, as admin):**
1. Grant yourself the admin node: `/lp user <you> permission set houseofel.quests.admin true`. You also need
   `houseofel.hel.use`.
2. Stand where the NPC should go and run `/npc create Errand Giver`. The new NPC is selected; run `/npc id` to get its
   number.
3. In `plugins/HEL-Quests/config.yml`, set `errand_giver:` to that number. Then run `/hel quest reload`. It should say
   `1 loaded, 0 rejected` with no "not bound" note.

**Java:**
1. Right-click the NPC. A dialog opens with the two lines and the buttons "Sure, I'll help" / "Not right now".
2. Click "Not right now". You see the decline line. Right-click again and the offer comes back.
3. Accept. You see "Wonderful! Bring me 3 oak logs…".
4. With 1 oak log, right-click. You see "Still need those 3 oak logs" and (1/3 Oak Log). Your log is not taken.
5. With 3 or more logs, right-click. You see the completion lines and "Reward: 1 Diamond". Exactly 3 logs are gone and
   you have 1 diamond.
6. Right-click again. You see only the "already done" line, and no second diamond.
7. Relog, then right-click. You still see "already done". `/hel quest status <you>` shows
   `first_errand: completed, reward claimed`.
8. Restart the server, then check the same thing.
9. `/hel quest reset <you> first_errand`, then right-click. The offer comes back.

**Bedrock (Floodgate player):**
1. Right-click the NPC. A form opens with the dialogue and two buttons.
2. Repeat Java steps 2–7 on the Bedrock player. Their name in commands usually starts with `.`.
3. Closing the form with X does nothing: the quest is not accepted and not declined.

**Bad file:**
1. Copy `first_errand.yml` to `broken.yml`, then change its `id` to `broken` and `item: oak_log` to `item: oak_lgo`.
2. Run `/hel quest reload`. You get `1 loaded, 1 rejected` with
   `REJECTED broken.yml: 'steps[0].item' = 'oak_lgo' is not a Minecraft item`. First Errand still works.
   Delete `broken.yml` afterwards.

## Known limits of this slice (by design)

- Only `deliver` and `talk` steps exist. There are no kill, location or timed steps, no quest log, and no
  prerequisites.
- The NPC is bound by editing config plus a reload. There is no bind command.
- If one NPC gives several quests, it offers the first one in file-name order that the player hasn't finished.
- Rewards are items only.
