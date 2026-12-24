# Scythe V2: how it fits together (2026-12-24)

Built and running on dev: Bedrock pack 1.0.59, client mod 0.4.3 (branch `scythe-v2-client`). Not on live. Nobody has seen it on Bedrock yet.

- **Art:** this folder makes everything from the approved scripts and clips. `port_spike_packs.py` builds both packs; `java_bake.py`
  bakes the Java item models (cached in `build/weapons-packs/scythe-java.pickle`, first run about 2 minutes); `java_clips.py` writes the
  client mod's `scythe.json`.
- **Her skill on Bedrock:** the player clip sets a public variable, the held scythe reads it; `mark_variant` is the fallback. Start times
  are kept on the player, so a clip survives the item changing form.
- **Effects:** `fx/ScytheFx` draws one Bedrock entity per effect (variant = phase * 1000000 + pitch * 1000 + length) and one ItemDisplay
  per effect for Java (`ScytheDisplays`, flipping through frames at 20 a second). `ScytheHand` shows the breaking scythe on Java.
- **Rules:** looks and rules change apart (`isForm` at once, look at tick 36 / 15). `StandStill` holds her and always lets go.
- **Config:** servers keep their old config.yml: run `migrate_config.py <config.yml>` once.
- **Checks:** `/heltest spawn 6` (dev only, `tools/weapons/test-players`), then `/hel weapon scythe-test <part>`. Run `scythe-letgo` alone:
  it acts out a server stop, which lets everyone go. Look at a skill: `/hel weapon scythe-show <player> <skill|all> [normal|eclipse]`.
- **Iris:** the glow is registered as ENTITIES. EMISSIVE_ENTITIES adds colours together and makes black see-through.
