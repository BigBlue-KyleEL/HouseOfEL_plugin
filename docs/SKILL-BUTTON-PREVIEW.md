# Skill button preview: Veil Step on Bedrock (2026-11-06)

**Branch `dev`.** Dev server only. Nothing on `main` or live, nothing merged or pushed. No client mod or Voxyris change.

## What this tests
Can a button drawn by the Bedrock pack reach the server through a reserved hotbar slot?

The hotbar stays at 9 slots. The button selects **slot 8**. While the scythe is held, HEL-Weapons cancels that switch, so
the scythe stays in her hand, and counts it as a Veil Step press. Tapping the real slot 8 does the same, so the skill
still works if the drawn button ever breaks.

**Not built, as asked:** the dash, cooldown, invulnerability, effects, a cooldown display and any other skill buttons.
A press only logs and shows a chat line.

## Status: BUILT AND DEPLOYED ON DEV. NOTHING SEEN IN-GAME YET

| Part | Built | Checked without playing | Seen in-game |
|---|---|---|---|
| Slot rule + one-press-per-tap | ✅ | 6 unit tests | ❓ |
| Server: cancel + log + message | ✅ | Build, clean boot | ❓ |
| HUD button (pack 1.0.10) | ✅ | Pack validator; texture checked as an image | ❓ |
| Button sends slot 8 | ✅ | Slot ID checked in the game's own UI files (below) | ❓ |
| Shown only with the scythe | ✅ | Same data path as the Umbra bar (which passed) | ❓ |

**Build:** the HEL-Weapons build is green, with 59 tests and 0 failures. **Boot:** the dev server restarted at 21:12
with 0 players (checked over RCON), and the log has 0 ERROR lines.

## How it works

### Server (HEL-Weapons, `SkillBar` + `engine/SkillSlot`)
- **When it counts:** a Bedrock player switches from the scythe to the reserved slot (`skill-bar.veil-step-slot`,
  counted 1-9 as the player sees it). The switch (`PlayerItemHeldEvent`) is cancelled.
- **One tap, one press:** a press counts only if it comes at least `press-debounce-ms` (250) after the last counted
  press. A repeat inside that window is still cancelled, but not counted.
- **What a press does:**
  - Logs `[skill-bar] <name> Veil Step press #n (slot 8, N ms since the last)`.
  - Sends a chat line, "Veil Step button pressed (#n)". It's chat, not the action bar, so 10 taps show 10 numbered
    lines to count.
- **Not affected:**
  - other items in hand;
  - Java players;
  - `skill-bar.preview: false`.
- **Scythe already in slot 8:** nothing happens. Tapping slot 8 doesn't change slot, and switching away from it works
  normally. **In this case the button does nothing**, so the scythe should live in another slot (Kyle's tests use slot 1).
- **No effect on other systems:**
  - The slot switch is not an arm swing, so it can't start Reaping Arc.
  - The server's held item never changes, so the third-person animation state isn't touched.
  - Sneak + tap still goes to the Pact menu (`CombatListener` is unchanged).

### Slot ID (checked against the game's own files)
- The installed Bedrock game's vanilla UI (`XboxGames/.../resource_packs/vanilla/ui/hud_screen.json`) maps
  `button.slot8` to `button.slot_8` as a global mapping.
- `button.slot8` is the keyboard's "8" key. `button.slot_8` is what the HUD acts on, and selects the 8th slot.
- The drawn button therefore sends **`button.slot_8`**. If it doesn't select the slot in-game, the fallback is
  `button.slot8` (`SKILL_SLOT_BUTTON` in `port_spike_packs.py`, then a new pack version).

### Pack (Bedrock 1.0.10)
- **How it's added:** `ui/hel_weapons/skill_bar.json`, inserted into the HUD's `root_panel` with a
  `hud_screen.json` modification. Nothing is replaced, and the Umbra bar's two modifications are unchanged.
- **Look:**
  - 80x80 texture: near-black `#14080C` square, crimson `#B3122A` border, white-hot `#FFF3EE` right chevron, three
    crimson `#C8102E` streaks.
  - Crisp pixels, drawn on a 20x20 grid and scaled 4x.
  - The pressed picture swaps the border to white-hot.
  - Made by `tools/weapons/make_skill_button.py` and checked as an image: exactly those four colours.
- **Place:**
  - The default jump button is drawn by the game itself, not by HUD files, so the button can't be attached to it.
    Its spot is an estimate.
  - The button sits in a right-edge column 22% of the screen height wide, so its centre is 11% of the screen height
    in from the right edge. It is anchored bottom-right.
  - Its bottom edge is 26% of the screen height up.
  - It is 9.75% of the screen height square.
- **Size:**
  - Tablet 1180x820: about 80x80 px, centred about 90 px from the right edge, spanning about 213-293 px up from the
    bottom.
  - Phone 2400x1080 (landscape): about 105x105 px, about 119 px from the right, about 281-386 px up.
  - Everything follows screen height, like the touch controls do, so the button keeps the same feel on wide phones.
  - If it overlaps jump or sneak, or sits too high, the three numbers are `SKILL_SIZE`, `SKILL_COLUMN_W` and
    `SKILL_LIFT` in `port_spike_packs.py`. Moving it needs a new pack version.
- **Taps:** `prevent_touch_input: true` on the button, so a tap shouldn't also hit the world. Whether Bedrock honours
  this on a HUD button is part of test 7.
- **Visibility:** the button reuses the Umbra bar's hidden-tip data control and rule, so it shows only while a weapon
  is held. This was not hard, so there's no always-visible fallback in this build.

## Config keys (`plugins/HEL-Weapons/config.yml`, new)

| Key | Default | Meaning |
|---|---|---|
| `skill-bar.preview` | true | false = slot 8 behaves normally even with the scythe |
| `skill-bar.veil-step-slot` | 8 | reserved slot, 1-9 as the player sees it. The pack's button selects slot 8, so change both together |
| `skill-bar.press-debounce-ms` | 250 | one tap counts once |
| `skill-bar.veil-step-message` | "Veil Step button pressed" | chat line (a press number is added) |

## Files changed
- HEL-Weapons:
  - new `SkillBar.java`, `engine/SkillSlot.java`, test `engine/SkillSlotTest.java`;
  - changed `HELWeapons` (registers the listener), `engine/PlayerWeaponState` (a press debounce),
    `engine/WeaponSettings`, `config.yml`.
- Tools: new `tools/weapons/make_skill_button.py`; `tools/weapons/port_spike_packs.py` (`skill_button`,
  `BEDROCK_VERSION` 1.0.10).
- `docs/SKILL-BUTTON-PREVIEW.md` (this file).

## Dev server changes (backups: `Local Dev Server 26.1.2/plugin-backups/skill-button-20261106/`)

| File | Before | After |
|---|---|---|
| `plugins/HEL-Weapons-0.1.0-SNAPSHOT.jar` | `35c5fd4c...` | `ee0e9469...` |
| `plugins/Geyser-Spigot/packs/HEL-Weapons.mcpack` | 1.0.9 `09d6ab5f...` | **1.0.10** `7de81b49...` |
| `plugins/HEL-Weapons/config.yml` | `a02bfdaf...` (backup `HEL-Weapons-config.yml`) | `5194dec5...`: only the `skill-bar:` block added |

- **Not changed:** HEL-WeaponsExt, the Java pack, the Geyser mapping and the client mods.
- **Restart:** a clean RCON stop and start with 0 players.

**Rollback (server empty, or with Kyle's OK):**
1. Stop the server: `python rcon.py stop`.
2. Copy the three backed-up files back:
   - the jar to `plugins/`;
   - the mcpack to `plugins/Geyser-Spigot/packs/`;
   - `HEL-Weapons-config.yml` to `plugins/HEL-Weapons/config.yml`.
3. Run `start-headless.ps1`.

To switch off only the server part, set `skill-bar.preview: false` and restart. The button stays drawn, but slot 8 then
selects normally.

## Later (not done)
- **Modpack:** nothing (Bedrock only).
- **Live bundle:** this preview should not go live as-is. If kept, it needs the new HEL-Weapons jar, pack 1.0.10 and the
  `skill-bar` block.

## Round 1 (2026-11-07): the button didn't appear
- **Kyle:** no button showed. The server log has no Veil Step presses either, so the problem was drawing, not the
  server.
- **Cause:** in Bedrock's UI, `%y` means "a share of this control's OWN height". Vanilla only uses it in a width (e.g.
  `["100%y", "100%"]`, `["177.78%y", "100%"]`). Pack 1.0.10 gave the button `["9.75%y", "9.75%y"]`, so its height
  pointed at itself, and the button was almost certainly drawn 0 px tall.
- **Fix, pack 1.0.11:**
  - The button is now `["100%y", "9.75%"]`: height = 9.75% of the screen height, width = its own height. That's the
    same 80x80 on Kyle's tablet.
  - The button also gets its own `hover` picture instead of reusing `default`.
  - Nothing else changed: same spot, art, slot ID and server code.
- **Backup:** the 1.0.10 pack is backed up as `plugin-backups/skill-button-20261106/HEL-Weapons.mcpack.v1-1.0.10`.
  The new pack is `f0d37c1f...`.

## Round 2 (2026-11-07): the button shows; tap + hold mined blocks
- **Kyle:** the Veil Step button appears. On touch with the scythe, though, tap + hold on a block broke the block while
  the arm kept attacking. He wants no block breaking with the scythe; continuous attacking is fine.
- **Fix (HEL-Weapons, `ScytheNoMining`):** while a Bedrock player holds the scythe in the main hand, a transient
  `block_break_speed` x0 modifier sits on the player. Geyser works out Bedrock mining progress from that attribute
  (`BlockUtils.getPlayerDestroySpeed` reads `SessionPlayerEntity.getBlockBreakSpeed`, checked in the Geyser jar), so the
  block never cracks through. A cancelled `BlockBreakEvent` backs it up (creative breaks instantly). Attacks, Java
  players and other items are untouched. The modifier follows slot changes, hand swaps and joins, plus a check every 5
  ticks; it's removed on quit and plugin disable (transient, never saved).
- **Config:** `bedrock.scythe-no-mining: true` (false = Bedrock can mine with the scythe again).
- **Not changed:** the pack (still 1.0.11), the button, Pact, Reaping Arc, Umbra.
- **Deploy:** jar `9c102704...` (backups of the previous jar `b614865c...` and config in
  `plugin-backups/scythe-no-mining-20261107/`); the server config gets only the `bedrock:` block. Restarted at 13:29
  with 0 players, 0 ERROR lines.

## Round 3 (2026-11-07): mining fixed; hold on air didn't attack
- **Kyle:** tap + hold no longer breaks blocks, but holding on air (nothing in reach) didn't swing the scythe.
- **Cause:** on Bedrock touch, a long-press on air arrives as repeated "use" (right-click) reports, and a tap on a block in
  reach as one use. The scythe treated a use as a right-click and even ignored the arm swing right after it, so nothing
  attacked. (Narashi's session found the same for the staff.)
- **Fix (`CombatListener`):** for a Bedrock player holding a Reaping Arc weapon and not sneaking, those uses are attack
  clicks: through the same gate as a swing (one click per 250 ms dedupe window; a swing mid-way queues one more), then
  `ReapingArc.click`. Sneaking keeps the old behaviour, so sneak + tap still opens the Pact menu.
- **Config:** `bedrock.scythe-hold-attacks: true` (false = the old behaviour).
- **Deploy:** jar `c96a9013...` (it has the other session's staff work too; backups in
  `plugin-backups/scythe-hold-attacks-20261107/`); server config gets only the new line. Restarted at 13:48 with 0
  players, 0 ERROR lines.

## Round 4 (2026-11-08): hold on empty air, for real (hold-to-use scythe)
- **Why round 3 wasn't enough:** Narashi's session traced Kyle's phone (touch, classic controls) on 2026-11-07. A finger
  held on empty sky sends ONE "use" after the long-press delay and then nothing: no repeats, no flag, no release. So the
  scythe attacked once and stopped. On a block or mob the phone repeats attack signals, which is why hold works there.
- **Fix: the scythe is a hold-to-use item** (the mechanism from Narashi's staff, which Kyle confirmed on 2026-11-08). For a
  usable item the phone reports both the press and the release, so the server sees the hand raised the whole time.
  - `ScytheHold` (new): adds the item components on create and to old scythes when held (`WeaponItems.customize` /
    `refresh`): CONSUMABLE (3600 s, no pose, silent, no particles), USE_EFFECTS (sprint allowed, full walk speed),
    max stack 1. Cancels `PlayerItemConsumeEvent` for the scythe. Every tick, a Bedrock player (not sneaking) with the
    hand raised and the scythe in hand feeds an attack click through the normal swing gate into Reaping Arc.
  - `CombatListener`: the Bedrock scythe "use" on air no longer denies the item use (the hold must start); on a block it
    stays denied (a netherite hoe would till).
  - Geyser mapping (`port_spike_packs.py geyser_mapping`, `SCYTHE_HOLD_SECONDS` = 3600, both forms): the same
    consumable / use_effects / max_stack_size components. The resource pack itself is byte-identical, so no version bump.
- **Java:** unchanged. A Java right click still denies the use (no hand raise), and the hold loop is Bedrock only: a Java
  attack is a left click that Better Combat animates on the player's own screen.
- **Form switch:** `setForm` only edits the item's meta (components stay); the 1 s refresh re-adds them if missing.
- **Deploy:** jar `3fe5be41...`, mapping `hel_weapons.json` `1f6e968a...` (backups in
  `plugin-backups/scythe-hold-to-use-20261108/`). Restarted at 10:57 with 0 players: 0 ERROR lines, "Registered 29
  custom items" (same count), no Geyser warnings.

## Round 5 (2026-11-08): old scythes never became hold-to-use
- **Kyle:** still one swing. A temporary trace showed his scythe had no CONSUMABLE component, so the hold never started.
  The old-item refresh checked for USE_EFFECTS, which every item has by default, so it never ran on old scythes.
- **Fix:** the refresh checks CONSUMABLE. With a freshly given scythe the trace showed the hand raised the whole hold
  (one 24 s hold fed 94 clicks, about 51 swings at the normal combo pace, stopping on release). **Kyle: worked.**
- **Same check in Narashi's staff** (`BubbleStream` tick): old staffs would stay plain too. Left for the staff's session.
- Temporary trace removed. Jar `fdd23fc0...`; restarted 11:13 with 0 players, 0 ERROR lines, 29 custom items.
