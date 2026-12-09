# Reaper's Hook: miriyoku's grapple (2026-11-21)

**Branch `dev`.** Dev server only (`Local Dev Server 26.3`). Nothing on `main` or live, nothing merged or pushed.

## Status: DONE ON DEV, TESTED IN-GAME BY KYLE (2026-12-09)

Kyle's picks (2026-11-21): 25 blocks, 8 s cooldown; mobs are always dragged to her (any size); the button sits above
Veil Step's; Eclipse Form catches every mob within 2 blocks of the first one too.

## How it works (`ReapersHook`, `engine/ReapersHookRules`)
- **Input:** the new button above Veil Step's selects reserved slot 7; `SkillBar` (now one binding per skill) cancels
  the switch and calls `ReapersHook.press`. Tapping the real slot 7 works too. Bedrock only.
- **Throw:** a chain flies where she looks (screen centre), 3 blocks a tick, up to 25 blocks. It passes through pets,
  villagers and Helper NPCs (Reaping Arc's filter) and catches mobs, other players (allies) and blocks.
- **Block:** she's reeled to it (1.3 b/t), with a hop at the end when it's above her (onto a ledge). Stops when she
  arrives, gets stuck, or after 2 s.
- **Mob / ally:** dragged to 1.8 blocks in front of her (1.2 b/t, a little lift). Eclipse: up to 6 more mobs within
  2 blocks of the caught one come along.
- **Letting go:** press again or sneak. A Veil Step dash also lets go.
- **Cooldown:** 8 s from the throw; a miss only 2 s. No fall damage while being reeled or dragged.
- **Button countdown:** hidden tip `helhook:h<digit>` (heartbeat on tick 5; Umbra 0, Veil Step 10), the Veil Step
  overlay's twin.
- **Effects:** Bedrock pack particles `hel_weapons:hook_chain[_e]` (a link every 0.6 b, redrawn each tick) and
  `hook_tip[_e]`; Java viewers get crimson dust; sounds: fishing-bobber throw + chain, trident hit / return.

## Config: `reapers-hook:` in `plugins/HEL-Weapons/config.yml`, plus `skill-bar.reapers-hook-slot: 7`.

## Pack 1.0.16
- the hook button (`skill_hook[_pressed].png`, `make_skill_button.py`) at `HOOK_LIFT` -37.25%, slot index 6;
- its countdown overlay; the chain particles;
- the temporary Veil Step countdown readout (`SKILL_DEBUG`) removed.

## Dev server changes (backups: `Local Dev Server 26.3/plugin-backups/reapers-hook-20261121/`)
- `plugins/HEL-Weapons-0.1.0-SNAPSHOT.jar` `a544fcbe...` -> new build;
- `plugins/Geyser-Spigot/packs/HEL-Weapons.mcpack` 1.0.15 `f2175e13...` -> **1.0.16** `1254ef46...`;
- config: the `reapers-hook:` block and `skill-bar.reapers-hook-slot` added.

Not changed: Geyser mapping, HEL-WeaponsExt, Java pack, client mods. Restarted 14:19 with 0 players: "5 skill(s)",
HEL-WeaponsExt enabled. The Denizen / MythicMobs startup errors were already there before.

**Rollback (server empty):** `rcon.py stop`, copy the three backups back (the mcpack as `HEL-Weapons.mcpack`), start
hidden. Or set `reapers-hook.enabled: false` and restart.

**Note:** `Local Dev Server 26.3/start-headless.ps1` still points at the 26.1.2 folder and jar; this restart started
`paper-26.3-249.jar` directly (hidden).

## Unknowns to watch in testing
- How smooth the reel feels on Bedrock (it's server-sent velocity each tick, like knockback).
- Whether 45 chain pixels a tick read as a chain or flicker.
- Aiming on touch: it uses where the camera looks, not where she taps.

## Round 1 (2026-11-21): both buttons selected slot 1
- **Kyle:** tapping either skill button just selects the first hotbar item; the dash only works by tapping the real
  slot 8. The log has no Reaper's Hook press at all, and every Veil Step press came from the real slot.
- **Cause:** the buttons sat loose in a plain panel, with `collection_index` set in their template, so the game used
  index 0 (slot 1). This was likely true of the Veil Step button since 1.0.14 too; the earlier dashes came from the
  real slot / the 8 key.
- **Fix, pack 1.0.17:** laid out like the game's own fixed-slot buttons (vanilla realms slot picker): direct children of
  a vertical stack panel that names `hotbar_items`, with `collection_index` on each instance (hook 6, Veil Step 7). The
  countdowns are a matching stack on top. Same spots and art. Server code unchanged.
- If this still selects slot 1, the next step is the vanilla hotbar's own way: a `grid` over `hotbar_items`.
- Deploy: pack `946ba6a2...` (1.0.16 kept as `plugin-backups/reapers-hook-20261121/HEL-Weapons.mcpack.v1.0.16`).
  Restarted 17:19 with 0 players.

## Round 2 (2026-11-21): Veil Step button works; the hook button did nothing; real slot 8 still dashed
- **Log:** 13 Veil Step presses from the button, no Reaper's Hook press at all.
- **Cause (hook):** the scythe was in slot 7 (Kyle kept it there in round 1 so the dash worked). A button that selects
  the slot she's already on sends nothing, so slot 7's hook could never fire.
- **Fix (server):** `SkillBar` keeps the scythe out of the reserved slots. If a Bedrock player holds it in slot 7 or 8,
  it moves to the first empty slot (else swaps with slot 9), gets selected, and she gets a chat line.
- **Kyle:** the skill button should be the only trigger, not a tap on the real slot 8. The server can't tell them apart
  (both are the same slot select), so **pack 1.0.18** covers the real hotbar slots 7 and 8 with a dim square that takes
  the tap and does nothing, only while the scythe is held. It copies the touch hotbar's frame (vanilla
  `hotbar_panel_pocket`: `#hotbar_offset_x/y`, `#hotbar_size_x/y`, 1 px cap, left ellipsis 10% when shown, 9 slots in
  90%). On PC the 8 key still dashes (keyboard, no cover).
- **To check:** the dim squares sit exactly on slots 7 and 8.
- Deploy: jar + pack `1e82faec...` (1.0.17 and the previous jar kept in `plugin-backups/reapers-hook-20261121/`).
  Restarted 18:52 with 0 players.

## Round 3 (2026-11-22): ledge hop, passive mobs, slash-style chain (pack 1.0.19)
- **Ground pulls stuck:** a hook on the top face put her feet target a block underground. The drop now depends on the
  hit face (top: on the block; wall: a body-height below; ceiling: hang below).
- **Cows and pigs passed through:** the hook used Reaping Arc's enemy filter. Now any mob (never NPCs, armor stands or
  protected entities) plus other players.
- **Chain look:** "same style as our slash effect". One burst per ~2-block segment; HEL-WeaponsExt particle messages
  now carry Molang variables (`vars`), so the pack gets the segment's direction and length and fills it with crisp
  streaks along it (white-hot / crimson / near-black) plus dropping blood pixels that crumble in ~0.3 s. Kyle: okay.

## Round 4 (2026-12-02): ledge hop sized to the real ledge
- A fixed 2.5-block hop missed a 2-block lip (she can stop up to ~3 blocks below the top). On a wall hit the hop finds
  the cliff top above the hooked block (first solid block with 2 free above, up to 4 up), jumps that high plus a
  margin (`ReapersHookRules.hopVelocity`, Minecraft player physics), then pushes her forward once she is above it.
- Margin 0.4 still missed a few 3.5-4 block ledges on Bedrock, so 0.8 (max hop 0.95, about 5.4 blocks). Passed.

## Round 5 (2026-12-07): Eclipse multi-hook radius; slot covers placed by the game
- Multi-hook stays Eclipse-only (Kyle); radius 2 -> 4 blocks, up to 6 extra mobs.
- Slot 7-8 covers sat half a slot too high (they copied the hotbar's frame). Now they live inside the game's own
  hotbar: pack 1.0.21 replaces the grid in vanilla `hotbar_panel_pocket` with a same-size panel holding the grid plus
  the cover row (a `replace` modification takes ONE control as its value; 1.0.20 gave a list and nothing changed),
  and adds a fixed-size cover to the classic `hotbar_grid_frame` (slots 20 x 22 units, 7-8 = x 120..160).
  Kyle (2026-12-09): "perfectly dimmed".
- `.KyleEL9084` made operator on the dev server for testing (Kyle's request).

## Tested in-game (Kyle)
Button above Veil Step; block grapple; ledge hop; mob drag incl. passive mobs; ally pull; Eclipse multi-hook (at 2 b;
4 b not separately tried); let go by tapping again and by sneaking; miss cooldown; scythe auto-moved out of 7/8;
real slots 7/8 covered.
