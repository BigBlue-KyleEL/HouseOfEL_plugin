package com.houseofel.weapons.engine;

import org.bukkit.util.Vector;

/**
 * ducky's rocket flight (Kyle 2027-01-02), pure. The server never knows a walking or flying player's speed, only the steps his game
 * reports, and those are as old as his ping. So: take his last step, let it coast for as long as it is old, add what was sent to
 * him meanwhile, and there is the speed he has when the next push reaches him. All speeds in blocks a tick.
 */
public final class Rocket {
    /** What he moves through: how much of his speed is left a tick later. */
    public enum Medium {
        GROUND(.546, 0), AIR(.91, .98), GLIDE(.99, .98), WATER(.8, .8), LAVA(.5, .5);

        final double flat, up;

        Medium(double flat, double up) {
            this.flat = flat;
            this.up = up;
        }
    }

    public static final double GRAVITY = .08;
    /** So fast he goes in the air by his own legs: that much does not coast away. */
    private static final double LEGS = .3;

    private Rocket() {
    }

    /** One tick later, left alone. {@code slippery}: the ground's own friction (0.6 is normal, ice 0.98); only used on the ground. */
    public static Vector coast(Vector v, Medium m, double slippery) {
        double flat = Math.hypot(v.getX(), v.getZ());
        double keep = m == Medium.GROUND ? slippery * .91 : m.flat;
        if (m == Medium.AIR && flat > 1e-9) keep = Math.max(keep, Math.min(1, LEGS / flat));
        double y = switch (m) {
            case GROUND -> -GRAVITY * .98;
            case AIR -> (v.getY() - GRAVITY) * m.up;
            default -> v.getY() * m.up;
        };
        return new Vector(v.getX() * keep, y, v.getZ() * keep);
    }

    /**
     * His speed when something sent now reaches him.
     *
     * @param step the last step he reported
     * @param sent what was sent to him since, oldest first: {@code sent[0]} as many ticks ago as his ping, the last one this tick
     * @param silent for so many ticks nothing has come from him although it should: his game hangs, and what was sent in them will
     *               reach him all at once, without coasting in between
     */
    public static Vector predict(Vector step, Vector[] sent, int silent, Medium m, double slippery) {
        Vector v = coast(step, m, slippery);
        for (int i = 0; i < sent.length; i++) {
            if (i > 0 && i < sent.length - silent) v = coast(v, m, slippery);
            if (sent[i] != null) v.add(sent[i]);
        }
        return v;
    }

    /** The speed after a push: never faster than {@code cap}, or than he already was; steering and braking always work. */
    public static Vector push(Vector now, Vector push, double cap) {
        Vector v = now.clone().add(push);
        double limit = Math.max(cap, now.length()), is = v.length();
        return is > limit && is > 1e-9 ? v.multiply(limit / is) : v;
    }

    /** How hard the n-th shot in a row pushes (0 = the first): like the old recoil at first, all of it from {@code build} on. */
    public static double power(int n, double first, double full, int build) {
        return first + (full - first) * Math.min(1, n / (double) Math.max(1, build));
    }

    /** So close to straight down a shot is all lift; from {@link #STEER} up it pushes him exactly the other way from his aim. */
    private static final double LIFT = 75, STEER = 60;

    /**
     * The push of a shot along {@code aim} (length 1). Nobody who runs and fires at his feet looks down at exactly 90 degrees, and
     * the little that then pushes backwards is as much as his legs give him in the air: it stopped him (2027-01-02).
     */
    public static Vector recoil(Vector aim, double power) {
        double down = Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, -aim.getY()))));
        double flat = Math.max(0, Math.min(1, (LIFT - down) / (LIFT - STEER)));
        return new Vector(-aim.getX() * power * flat, -aim.getY() * power, -aim.getZ() * power * flat);
    }

    /** From how high he would have to fall to come down this fast: what a push has left of his fall. */
    public static double fallen(double vy) {
        if (vy >= 0) return 0;
        double v = 0, h = 0;
        for (int i = 0; i < 400 && v > vy; i++) h -= v = (v - GRAVITY) * .98;
        return h;
    }
}
