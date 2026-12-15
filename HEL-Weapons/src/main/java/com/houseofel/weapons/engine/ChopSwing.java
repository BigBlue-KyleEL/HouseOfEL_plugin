package com.houseofel.weapons.engine;

/**
 * ducky's All Might Chop slam, as a heavy overhead swing (Kyle 2026-12-14: "pull it back first ... some kind of weight
 * behind the slam"): rear back, hang, crash down straight ahead, bounce, rest. Pure: ticks in, angle out. The Bedrock
 * pack animates the same numbers (tools/weapons/port_spike_packs.py CHOP_SWING / CHOP_BACK / CHOP_DOWN).
 */
public final class ChopSwing {
    public static final int BACK = 10, HANG = 4, DOWN = 5, REST = 12, FADE = 5;
    /** Tick the leek hits the ground (damage, ring, sound). */
    public static final int IMPACT = BACK + HANG + DOWN;
    public static final int END = IMPACT + REST + FADE;
    public static final double BACK_DEGREES = 42, DOWN_DEGREES = 88, BOUNCE_DEGREES = 9;
    private static final int BOUNCE = 6;

    private ChopSwing() {
    }

    /** Degrees from upright: negative = reared back over his head, +88 = flat on the ground in front of him. */
    public static double angle(double t) {
        if (t <= 0) return 0;
        if (t < BACK) return -BACK_DEGREES * Math.sin(Math.PI / 2 * t / BACK);      // slows into the top
        if (t < BACK + HANG) return -BACK_DEGREES;
        if (t < IMPACT) {
            double f = (t - BACK - HANG) / DOWN;
            return -BACK_DEGREES + (BACK_DEGREES + DOWN_DEGREES) * f * f * f;       // falls, faster and faster
        }
        double f = Math.min(1, (t - IMPACT) / BOUNCE);
        return DOWN_DEGREES - BOUNCE_DEGREES * Math.sin(Math.PI * f);
    }

    /** 1 until it has rested, then shrinks away. */
    public static double scale(double t) {
        return 1 - Math.max(0, Math.min(1, (t - IMPACT - REST) / FADE));
    }
}
