package com.houseofel.weapons.engine;

/** What ducky's guard stops, as the game's own shield does it: everything from the front half, seen from above. */
public final class GuardRule {
    private GuardRule() {
    }

    /**
     * @param yaw where he looks (Minecraft's degrees)
     * @param dx  from him to where the blow comes from
     * @param max degrees to either side; a shield has 90
     */
    public static boolean covers(double yaw, double dx, double dz, double max) {
        double l = Math.hypot(dx, dz), a = Math.toRadians(yaw);
        double dot = l < 1e-4 ? 0 : (-Math.sin(a) * dx + Math.cos(a) * dz) / l;
        return Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, dot)))) <= max + 1e-6;
    }

    /** Which guard clip comes after the one that plays. {@code on} null = the guard has just gone up. {@code over}: it has run to its end. */
    public static LeekClip next(LeekClip on, boolean over, boolean low, boolean moving) {
        LeekClip hold = low ? moving ? LeekClip.GUARD_LOW_WALK : LeekClip.GUARD_LOW : LeekClip.GUARD;
        if (on == null) return low ? LeekClip.GUARD_LOW_IN : LeekClip.GUARD_IN;
        boolean down = on.low || on == LeekClip.GUARD_SINK;
        if (down != low) return moving && !low ? LeekClip.GUARD : low ? LeekClip.GUARD_SINK : LeekClip.GUARD_RISE;
        if (on == hold || !on.loop && !over) return on;
        return hold;
    }
}
