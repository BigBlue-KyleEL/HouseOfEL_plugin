package com.houseofel.weapons.engine;

/**
 * miriyoku's skill clips (scythe V2, approved 2026-12-24). The numbers are the pack's own ({@code held.SKILLS} in
 * tools/weapons/scythe_v2/held.py): ScytheSkillTest compares them with what the pack builder wrote.
 */
public enum ScytheSkill {
    VEIL(1, 14, 6, true, false), VEIL_BACK(2, 14, 6, true, false), VEIL_LEFT(3, 14, 6, true, false), VEIL_RIGHT(4, 14, 6, true, false),
    HOOK_CAST(5, 60, 3, true, true), HOOK_MISS(6, 9, 3, true, false), HOOK_DRAG(7, 80, 3, true, true), HOOK_LET_GO(8, 10, 3, true, false),
    HOOK_PULL(9, 120, 99, false, true), HOOK_FLIP(10, 22, 17, false, false), HOOK_SKID(11, 12, 3, true, false),
    CRESCENT_THROW(12, 60, 3, true, true), CRESCENT_BURST(13, 16, 5, true, false), CRESCENT_COIL(14, 20, 3, true, true),
    CRESCENT_BURST_E(15, 16, 5, true, false),
    RIFT_CUT(16, 20, 8, true, false), RIFT_TWIN(17, 18, 8, true, false),
    ECLIPSE(18, 96, 52, false, false), EXHALE(19, 66, 16, false, false);

    /** The number the scythe in her own hands reads. */
    public final int id;
    /** Ticks it lasts at most. */
    public final int lasts;
    /** From this tick an attack ends it. */
    public final int free;
    /** Has an "_up" version that leaves root, waist and legs to the game (she is moving). */
    public final boolean up;
    /** Holds its last pose until the skill moves on. */
    public final boolean hold;

    ScytheSkill(int id, int lasts, int free, boolean up, boolean hold) {
        this.id = id;
        this.lasts = lasts;
        this.free = free;
        this.up = up;
        this.hold = hold;
    }

    public String clip(boolean moving) {
        return "v2_" + name().toLowerCase(java.util.Locale.ROOT) + (up && moving ? "_up" : "");
    }

    /** From this tick walking ends its quiet ending; -1 = never. */
    public int walkFree() {
        return hold || this == HOOK_FLIP ? -1 : this == EXHALE ? 21 : free;
    }

    /**
     * The number on her player entity, the second way the held scythe learns what plays (HEL-WeaponsExt "mark"): the
     * skill, a counter so the same skill twice is news, and how late it is sent (after her item changed).
     */
    public static int mark(ScytheSkill skill, int seq, int ticksLate) {
        return skill == null ? 0 : skill.id + 32 * (seq & 7) + 256 * Math.max(0, ticksLate);
    }

    /** What an effect with a turning rig reads: phase, pitch (Minecraft's, + = down) and length in blocks. */
    public static int rig(int phase, double pitch, double lengthBlocks) {
        return phase * 1000000 + (int) Math.round((Math.clamp(pitch, -90, 90) + 90) * 5) * 1000
                + (int) Math.clamp(Math.round(lengthBlocks * 16), 0, 999);
    }
}
