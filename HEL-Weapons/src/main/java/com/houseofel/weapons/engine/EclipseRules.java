package com.houseofel.weapons.engine;

/**
 * When miriyoku's scythe enters and leaves Eclipse Form (Kyle 2026-11-05: "Auto at 100").
 * <ul>
 *   <li>Umbra reaching its max while the Normal form is held transforms it automatically.</li>
 *   <li>In Eclipse Form Umbra drains (vault: "Umbra still drains in Eclipse Form"; the rate is a config placeholder until
 *       Pact's refill exists) and scythe hits don't refill it by default; at 0 the scythe returns to Normal.</li>
 * </ul>
 */
public final class EclipseRules {
    public enum Change { NONE, ENTER_ECLIPSE, EXIT_ECLIPSE }

    private EclipseRules() {
    }

    /** After Umbra changed while the weapon is held. */
    public static Change afterUmbraChange(int umbra, int max, boolean eclipseHeld, boolean autoEnter) {
        if (!eclipseHeld && autoEnter && umbra >= max) return Change.ENTER_ECLIPSE;
        if (eclipseHeld && umbra <= 0) return Change.EXIT_ECLIPSE;
        return Change.NONE;
    }

    /** Umbra a landed swing adds: none while in Eclipse Form unless configured. */
    public static int swingGain(int perSwing, boolean eclipseHeld, boolean gainInEclipse) {
        return eclipseHeld && !gainInEclipse ? 0 : perSwing;
    }
}
