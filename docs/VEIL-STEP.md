# Veil Step: miriyoku's dash (2026-11-08)

**Branch `dev`.** Dev server only. Nothing on `main` or live, nothing merged or pushed. No client mod change.

## Status: BUILT AND DEPLOYED ON DEV. NOT SEEN IN-GAME YET

| Part | Built | Checked without playing | Seen in-game |
|---|---|---|---|
| Dash (direction, distance, walls, steps) | ✅ | Build; direction rules unit-tested | ❓ |
| 0.5 s invulnerable | ✅ | Build | ❓ |
| 5 s cooldown + one air dash | ✅ | Rules unit-tested | ❓ |
| Eclipse: longer + damages enemies passed through | ✅ | Build | ❓ |
| Countdown on the Bedrock button (pack 1.0.13) | ✅ | Pack validator | ❓ |
| Effects: Bedrock pixels, Java dust, sound | ✅ | Pack validator | ❓ |

HEL-Weapons: 65 tests, 0 failures. Dev server restarted at 11:22 with 0 players: 0 ERROR lines, "4 skill(s)",
"Registered 29 custom items".

## How it works (`VeilStep`, `engine/VeilStepRules`)
- **Input:** the Veil Step button above jump. It selects reserved slot 8; `SkillBar` cancels the switch and calls
  `VeilStep.press` (one press per tap, 250 ms debounce). Tapping the real slot 8 works too. Bedrock only (Java players
  never get a reserved slot).
- **Direction:**
  - first choice: her actual movement over the last 3 ticks, if at least 0.25 blocks;
  - else the movement keys / joystick, if the client reports them;
  - else where she's looking.
  It's always horizontal. The log names which one it used (`moving` / `input` / `look`).
- **Movement:** 7 blocks (Eclipse 10) over 4 ticks (0.2 s).
  - She's moved a slice each tick, checked in 0.25-block steps against blocks.
  - She steps up anything up to 0.6 high (slabs, stairs) and stops early at a wall.
  - Her camera isn't touched.
  - In the air she keeps her height during the dash, and fall distance is reset.
  - At the end she keeps a little speed (0.25 b/t) so she doesn't stop dead.
- **Invulnerable:** no damage for 0.5 s from the press. Void, `/kill`, suicide and the world border still apply.
- **Cooldown:** 5 s from the press.
- **Mid-air:** one dash in the air until she lands. On the ground only the cooldown limits it.
- **Refused presses** (cooldown, air dash used) give a soft click to her only and a log line.
- **Eclipse Form:** 10 blocks. Every enemy within 0.8 blocks of her body along the path takes 6 damage, once per dash.
  The target filter is Reaping Arc's (no players, pets, villagers or Helper NPCs). Hit sparks as usual.
- **Button countdown:**
  - HEL-Weapons sends a hidden tip `helskill:v<digit>`: seconds left, rounded up, 0 = ready.
  - It's sent when the digit changes, and every second on tick 10. The Umbra bar's heartbeat is on tick 0, so the two
    don't land in the same tick.
  - The pack keeps it with a twin of the Umbra bar's data control. While the digit isn't 0, the button is dimmed
    (near-black, 72%) and shows the digit in white-hot.
- **Effects:**
  - Bedrock: `hel_weapons:veil_burst` at both ends and `veil_trail` every 0.5 blocks along the path. Crisp pixels:
    white-hot burst crumbling to crimson and near-black. Eclipse variants `_e` are void violet / near-black crimson.
  - Java viewers: crimson dust (Eclipse: dark wine).
  - Sound for everyone nearby: illusioner mirror-move plus a soft wind burst.

## Config (`veil-step:` in `plugins/HEL-Weapons/config.yml`)
| Key | Default | Meaning |
|---|---|---|
| `enabled` | true | false = the button goes back to the preview chat line |
| `distance` / `eclipse-distance` | 7 / 10 | blocks |
| `dash-ticks` | 4 | how long the dash takes |
| `invulnerable-ms` | 500 | |
| `invulnerable-except` | VOID, KILL, SUICIDE, WORLD_BORDER | damage that still applies |
| `cooldown-ms` | 5000 | |
| `min-moved` | 0.25 | below this (blocks over 3 ticks) she counts as standing still |
| `end-carry` | 0.25 | speed kept after the dash |
| `eclipse-damage` / `eclipse-hit-radius` | 6 / 0.8 | Eclipse dash-through hit |
| `deny-sound` | true | soft click on a refused press |
| `bedrock-cooldown-on-button` | true | the countdown |
| `trail-spacing` | 0.5 | blocks between trail bursts |

## Dev server changes (backups: `plugin-backups/veil-step-20261108/`)
| File | Before | After |
|---|---|---|
| `plugins/HEL-Weapons-0.1.0-SNAPSHOT.jar` | `fdd23fc0...` | `5ee4e006...` |
| `plugins/Geyser-Spigot/packs/HEL-Weapons.mcpack` | 1.0.12 `8b82007e...` | **1.0.13** `fc7a848a...` |
| `plugins/HEL-Weapons/config.yml` | backup `HEL-Weapons-config.yml` | only the `veil-step:` block added |

Not changed: the Geyser mapping, HEL-WeaponsExt, the Java pack and the client mods.

**Rollback (server empty):** stop over RCON, copy the three backups back (the mcpack as `HEL-Weapons.mcpack`), then run
`start-headless.ps1`. Or set `veil-step.enabled: false` and restart.

## Unknowns to watch in testing
- **Joystick direction:** if Geyser doesn't pass touch movement to the server, the "moving" check still works (it reads
  her real movement), as long as she's actually moving when she taps.
- **Teleport feel on Bedrock:** she's moved by 4 small server teleports. It may look like a quick blink-slide rather
  than a smooth slide.
- **Countdown:** depends on Bedrock passing a second hidden-tip stream to the HUD, like the Umbra bar does.

## Round 1 (2026-11-08): the button did nothing
- **Kyle:** tapping the button does nothing. The logs show the button had **never** reached the server, not even in the
  preview (no `[skill-bar]` press in any log since 1.0.10).
- **Cause:** the button sent `button.slot_8`. That's the keyboard "8" key's global mapping, not something a HUD button
  can send.
- **Fix, pack 1.0.14:** the button now works like the game's own touch hotbar slots (vanilla `ui.brarchive`, hud
  `gui_hotbar_slot_button_prototype`): `menu_select` -> `button.hotbar_select`, inside the `hotbar_items` collection,
  collection index 7 (= slot 8). Same spot, art and countdown. Server code unchanged.
- **Server-side check:** tapping the real hotbar slot 8 with the scythe in another slot should dash too. That shows
  whether the server part works independently of the button.
- Deploy: pack `14ab8697...` (1.0.13 backed up in `plugin-backups/veil-step-20261108/`). Restarted 11:48 with 0 players,
  0 ERROR lines.

## Round 2 (2026-11-09): PC test with the 8 key; the dash turned her camera
- **Server log of Kyle's PC session:**
  - 12 dashes, all a full 7 blocks except one (0 blocks, "stopped at a wall"; to be confirmed whether he was against a
    block);
  - "moving", "input" and "in the air" all seen, so Bedrock does send movement keys;
  - every press inside the cooldown was refused.
- **Kyle:** after the dash she always faces one fixed direction. Direction must not change during or after the dash.
- **Cause:** each slice teleported with yaw/pitch 0 plus Paper's "relative rotation" flags. Paper deprecated those for
  removal and ignores them, so the 0 was applied as-is (facing south).
- **Fix:** each slice teleports to her location with her current rotation; no flags. Jar `3f1eedc8...` (previous backed
  up as `HEL-Weapons-0.1.0-SNAPSHOT.jar.v1-5ee4e006`). Restarted 15:27 with 0 players, 0 ERROR lines.
- **Possible side effect:** if she's turning the camera during the 0.2 s dash, it may snap back by a few degrees
  (to the last rotation the server had).

## Round 3 (2026-11-09): first-person effects; countdown readout
- **Kyle:**
  1. The 0-block dash was against a 2-block cliff face, so it correctly stopped at the wall.
  2. Effects show, but the dasher needs something to see in first person.
  3. No countdown shown (PC).
- **First person (new):**
  - **Streaks:** each dash tick, a ring of 6 small pixel bursts at 1.3 and 2.6 blocks ahead of her eye, 0.9 blocks off
    the centre line, so never in the middle of her view. She moves ~1.75 b/tick, so they rush past.
    - Particles `hel_weapons:veil_streak[_e]`.
    - Sent to her alone: HEL-WeaponsExt particle messages now take an optional `viewer`.
  - **Kick:** a small positional camera shake (0.06 for 0.2 s) at the press, via Geyser's public camera API
    (`GeyserConnection#camera().shakeCamera`). New WeaponFxEvent type `shake`.
  - Config `veil-step.first-person.streaks / shake / shake-seconds` (shake 0 = off). Bedrock only.
- **Countdown:** **TEMPORARY** readout beside the button (`SKILL_DEBUG` in `port_spike_packs.py`). It shows what the HUD
  keeps (`kept=helskill:v3`) and the latest tip, always visible. If it never says `helskill`, the tips don't reach
  the HUD; if it does but no digit shows, the overlay is the problem.
- **Deploy:**
  - jar `a544fcbe...`, extension `966fc737...`, pack **1.0.15** `f2175e13...`, plus the config lines;
  - backups in `plugin-backups/veil-step-fp-20261109/`;
  - restarted 15:37 with 0 players, 0 ERROR lines, extension listening.
