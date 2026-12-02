package com.houseofel.weapons.engine;

/**
 * Reaper's Hook (miriyoku's grapple, Kyle 2026-11-21): pure rules, no Bukkit, so they can be unit tested.
 * <ul>
 *   <li>What a catch does: a block pulls her to it; a mob or an ally is dragged to her (every mob, any size).</li>
 *   <li>A miss gets a short cooldown instead of the full one.</li>
 *   <li>The reel: how fast something is pulled toward its end point, slowing down for the last stretch.</li>
 *   <li>The Bedrock button's cooldown digit, sent as a hidden tip {@code helhook:h<digit>}.</li>
 * </ul>
 */
public final class ReapersHookRules {
    public static final String TIP_PREFIX = "helhook:";

    private ReapersHookRules() {
    }

    /** What the chain caught. */
    public enum Catch { BLOCK, MOB, ALLY, MISS }

    /** Cooldown after a throw: a miss only gets the short one. */
    public static long cooldownMs(Catch c, long fullMs, long missMs) {
        return c == Catch.MISS ? Math.min(fullMs, missMs) : fullMs;
    }

    /**
     * The reel's velocity (blocks per tick) for something at offset (dx, dy, dz) from where it should end up, or
     * {@code null} once it is within {@code arrive} blocks. Full {@code speed} far out; over the last stretch it slows
     * (never below {@link #MIN_REEL}) so the target doesn't overshoot.
     */
    public static double[] reel(double dx, double dy, double dz, double speed, double arrive) {
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (d <= arrive || d < 1e-9) return null;
        double s = Math.min(speed, Math.max(MIN_REEL, (d - arrive) * 0.7));
        return new double[]{dx / d * s, dy / d * s, dz / d * s};
    }

    public static final double MIN_REEL = 0.35;

    /** How far the chain's tip is after {@code ticks} ticks of flight, capped at the range. */
    public static double flown(int ticks, double speed, double range) {
        return Math.min(range, Math.max(0, ticks) * speed);
    }

    /**
     * The upward speed (blocks/tick) that lifts her at least {@code height} blocks, with Minecraft's player physics
     * (each tick: move, then speed = (speed - 0.08) * 0.98). Capped at {@code max}.
     */
    public static double hopVelocity(double height, double max) {
        if (height <= 0) return 0;
        for (double v = 0.05; v < max; v += 0.01) {
            if (peak(v) >= height) return v;
        }
        return max;
    }

    /** How high a hop with upward speed {@code v} rises (blocks). */
    public static double peak(double v) {
        double y = 0, top = 0;
        for (int t = 0; t < 60 && v > 0; t++) {
            y += v;
            top = Math.max(top, y);
            v = (v - 0.08) * 0.98;
        }
        return top;
    }

    /** The hidden-tip code for the button: {@code h} + the seconds left (rounded up, 0 = ready, at most 9). */
    public static String code(long remainingMs) {
        return "h" + VeilStepRules.shownSeconds(remainingMs);
    }
}
