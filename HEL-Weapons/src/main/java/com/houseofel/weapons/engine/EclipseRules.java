package com.houseofel.weapons.engine;

/**
 * When miriyoku's scythe enters and leaves Eclipse Form (Kyle 2026-11-05: "Auto at 100").
 * <ul>
 *   <li>Umbra reaching its max while the Normal form is held transforms it automatically.</li>
 *   <li>In Eclipse Form Umbra drains, and hits refill it a little per mob (Kyle: ~0.5 per mob hit, so she can stay in
 *       the form as long as she keeps fighting); at 0 the scythe returns to Normal.</li>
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

    /** Umbra one swing earns: a flat amount if it hit anything, plus an amount per mob hit (per form, in config). */
    public static double swingGain(int mobsHit, double perSwing, double perMob) {
        return mobsHit <= 0 ? 0 : perSwing + perMob * mobsHit;
    }
}
