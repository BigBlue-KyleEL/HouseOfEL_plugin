package com.houseofel.weapons.engine;

/**
 * Veil Step (miriyoku's dash, Kyle 2026-11-06): pure rules, no Bukkit, so they can be unit tested.
 * <ul>
 *   <li>Direction: the way of the double-tapped arrow, relative to where she looks (horizontal).</li>
 *   <li>One use in mid-air until she lands; on the ground only the cooldown limits it.</li>
 * </ul>
 */
public final class VeilStepRules {
    public static final String TIP_PREFIX = "helskill:";

    private VeilStepRules() {
    }

    /** A horizontal unit direction. */
    public record Direction(double x, double z) {
    }

    /** The way of the double-tapped arrow ({@link DoubleTap} key) for someone looking along {@code yawDegrees} (0 = +z, 90 = -x). */
    public static Direction direction(int key, float yawDegrees) {
        double yaw = Math.toRadians(yawDegrees), fx = -Math.sin(yaw), fz = Math.cos(yaw);
        return switch (key) {
            case DoubleTap.BACK -> new Direction(-fx, -fz);
            case DoubleTap.LEFT -> new Direction(fz, -fx);    // strafe left = +90 degrees
            case DoubleTap.RIGHT -> new Direction(-fz, fx);
            default -> new Direction(fx, fz);
        };
    }

    /** Mid-air rule: a dash is allowed on the ground, or in the air if she hasn't used her air dash since landing. */
    public static boolean allowed(boolean onGround, boolean airDashUsed) {
        return onGround || !airDashUsed;
    }

    /** Seconds shown on a skill button: whole seconds left, rounded up; 0 = ready; at most 9 (one character). */
    public static int shownSeconds(long remainingMs) {
        if (remainingMs <= 0) return 0;
        return (int) Math.min(9, (remainingMs + 999) / 1000);
    }

    /** The hidden-tip code for the cooldown icon: {@code v} + the shown seconds digit, 0 = ready (no icon). */
    public static String code(long remainingMs) {
        return "v" + shownSeconds(remainingMs);
    }

    /** How far each tick of the dash moves, so {@code distance} is covered in {@code ticks} ticks. */
    public static double perTick(double distance, int ticks) {
        return distance / Math.max(1, ticks);
    }
}
