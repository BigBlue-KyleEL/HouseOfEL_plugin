package com.houseofel.weapons.engine;

/**
 * When miriyoku's scythe enters and leaves Eclipse Form (Kyle 2026-11-05: "Auto at 100").
 * <ul>
 *   <li>Umbra reaching its max while the Normal form is held transforms it automatically.</li>
 *   <li>In Eclipse Form Umbra drains, and hits refill it per mob (Kyle 2026-11-06: 2 per mob hit, half of Normal's gain,
 *       so she can stay in the form as long as she keeps fighting); at 0 the scythe returns to Normal.</li>
 * </ul>
 */
public final class EclipseRules {
    public enum Change { NONE, ENTER_ECLIPSE, EXIT_ECLIPSE }

    private EclipseRules() {
    }

    /** After Umbra changed while the weapon is held. */
    public static Change afterUmbraChange(double umbra, double max, boolean eclipseHeld, boolean autoEnter) {
        if (!eclipseHeld && autoEnter && umbra >= max) return Change.ENTER_ECLIPSE;
        if (eclipseHeld && umbra <= 0) return Change.EXIT_ECLIPSE;
        return Change.NONE;
    }

    /**
     * Umbra one swing earns: a flat amount if it hit anything, plus an amount per mob hit (per form, in config). At most
     * {@code maxMobs} mobs count per swing; 0 or less = no cap (the default, Kyle 2026-11-06).
     */
    public static double swingGain(int mobsHit, int maxMobs, double perSwing, double perMob) {
        if (mobsHit <= 0) return 0;
        int counted = maxMobs > 0 ? Math.min(mobsHit, maxMobs) : mobsHit;
        return perSwing + perMob * counted;
    }
}
