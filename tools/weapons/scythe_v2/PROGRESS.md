# Scythe V2: where the build stands (2026-12-24)

Done: all Bedrock art (this folder), pack 1.0.57 (`port_spike_packs.py`, validation and formula check green), HEL-WeaponsExt
messages `variant`, `mark`, `hold`, `fog`, `fade` and the 69 `hel_weapons:v2_*` entities. **The old look is already out of the
pack, but HEL-Weapons still asks for it: do not deploy this pack before the plugin side is written.** Nothing ran on a server yet.

Open: all HEL-Weapons code, config, Java art and client-mod clips, `scythe-show`, tests, dev run, live bundle, vault.

## Plugin plan
- `fx/ScytheFx`: carriers with a live variant = phase*1000000 + round((pitch+90)*5)*1000 + length px (pitch as Minecraft's);
  lifetimes in `src/test/resources/scythe_fx.txt`; everything ends on clear(). Slash, ghosts, exhale_cut at scale .9375, the rest 1.
- `ThirdPerson`: ready / ready_up (walking, air, water) / run (sprint) / hit1 / hit2 plus a skill state. `_up` when moving, never for
  eclipse, exhale, hook_pull, hook_flip. Mark = id + 32*seq + 256*ticks late; resend after an item change; 0 when a skill ends.
  Skill ids and "a click ends it from" ticks: `held.SKILLS`. Planned: lower most of those to 3 so an attack mid-skill shows
  (keep veil 6, pull 99, flip 17, rifts 8, bursts 5) and use the same table on the server.
- Hold (`Stand`): Bedrock `hold` message, Java speed/jump modifiers, drift correction with our own teleport ignored. Transformation
  0-50 immune (Pact's direct health loss too), acts from 52; Exhale held 0-15 without immunity, acts from 16, moving ends it from 21.
  Release on death, quit, world change, teleport, disable, scythe gone.
- Form: rules (PDC) at once, item look at tick 36 in / 15 out via refreshLooks. EclipseShroud waits for the transformation to end.
- Transformation: eclipse_o / eclipse_h at 0, sun_o / sun_h at 13 (yaw 0, at (0,71,34) and (0,100,-190) px turned by her yaw),
  slash_eclipse_e 43, release 46. Shake 12:.9 41:.8 46:2.6 48.6:1.2. White fade for her only, 41 to 42.7.
- Exhale: exhale_o / exhale_h 0, exhale_cut 1.5, blast 15. Shake 4.2:1.1 15:2.9.
- Hook: 2 ticks windup, hook_out from the orb: her view eye + (10.5,-9.5,-32) px turned by her look, others feet + (-2,20,-36) px
  * .9375 by yaw. On a catch hook_in sits on the target pointing back at the orb. Flip starts ~3 ticks before arriving, only for a hop.
- Crescent: 2 ticks windup; stop -> 3-tick clench -> every enemy within 3 blocks once for 3 (x Eclipse multiplier).
- Rifts: drawn centre 23/16 above the ground. veil_burst and veil_trail stay: ReapersTally and GaleHarvest use them.
- Config: servers keep their old config.yml, so release-ticks 41->46, bedrock swing 690->700, slash 300->150 ms, sound 300->200 ms and
  the crescent burst block must be edited in dev's and live's files too.
