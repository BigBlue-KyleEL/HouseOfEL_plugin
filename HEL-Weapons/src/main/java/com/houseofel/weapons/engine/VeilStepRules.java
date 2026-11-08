package com.houseofel.weapons.engine;

/**
 * Veil Step (miriyoku's dash, Kyle 2026-11-06): pure rules, no Bukkit, so they can be unit tested.
 * <ul>
 *   <li>Direction: the way she is moving; standing still, the way she is looking (horizontal).</li>
 *   <li>One use in mid-air until she lands; on the ground only the cooldown limits it.</li>
 *   <li>The Bedrock button's cooldown digit, sent to the HUD as a hidden tip {@code helskill:v<digit>}.</li>
 * </ul>
 */
public final class VeilStepRules {
    public static final String TIP_PREFIX = "helskill:";

    private VeilStepRules() {
    }

    /** Where the dash direction came from, for the log. */
    public enum Source { MOVING, INPUT, LOOK }

    /** A horizontal unit direction (x, z) and where it came from. */
    public record Direction(double x, double z, Source source) {
    }

    /**
     * Picks the dash direction.
     *
     * @param movedX       horizontal movement over the last few ticks (blocks)
     * @param movedZ       ...
     * @param minMoved     movement shorter than this counts as standing still (blocks)
     * @param forward      movement keys / joystick reported by the client (may all be false: not every client reports)
     * @param yawDegrees   where she looks (Minecraft yaw: 0 = +z, 90 = -x)
     */
    public static Direction direction(double movedX, double movedZ, double minMoved, boolean forward, boolean back,
                                      boolean left, boolean right, float yawDegrees) {
        double len = Math.hypot(movedX, movedZ);
        if (len >= minMoved && len > 1e-9) return new Direction(movedX / len, movedZ / len, Source.MOVING);
        double yaw = Math.toRadians(yawDegrees);
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);   // looking direction
        double lx = fz, lz = -fx;                          // her left (Minecraft: strafe left = +90 degrees)
        double ix = 0, iz = 0;
        if (forward) { ix += fx; iz += fz; }
        if (back) { ix -= fx; iz -= fz; }
        if (left) { ix += lx; iz += lz; }
        if (right) { ix -= lx; iz -= lz; }
        double il = Math.hypot(ix, iz);
        if (il > 1e-9) return new Direction(ix / il, iz / il, Source.INPUT);
        return new Direction(fx, fz, Source.LOOK);
    }

    /** Mid-air rule: a dash is allowed on the ground, or in the air if she hasn't used her air dash since landing. */
    public static boolean allowed(boolean onGround, boolean airDashUsed) {
        return onGround || !airDashUsed;
    }

    /** Seconds shown on the button: whole seconds left, rounded up; 0 = ready; at most 9 (one character). */
    public static int shownSeconds(long remainingMs) {
        if (remainingMs <= 0) return 0;
        return (int) Math.min(9, (remainingMs + 999) / 1000);
    }

    /** The hidden-tip code for the button: {@code v} + the shown seconds digit. */
    public static String code(long remainingMs) {
        return "v" + shownSeconds(remainingMs);
    }

    /** How far each tick of the dash moves, so {@code distance} is covered in {@code ticks} ticks. */
    public static double perTick(double distance, int ticks) {
        return distance / Math.max(1, ticks);
    }
}
