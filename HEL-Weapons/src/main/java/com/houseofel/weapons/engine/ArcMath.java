package com.houseofel.weapons.engine;

/** Geometry of a sweep: is a target inside the arc in front of the attacker, and which way knockback pushes it. */
public final class ArcMath {
    private ArcMath() {
    }

    /**
     * dx/dy/dz = target centre minus attacker eye; fx/fz = attacker's horizontal facing (unit).
     * Reach is measured to the near side of the target (halfWidth subtracted). arcDegrees is the total arc
     * (180 = everything in front, 360 = all around). Anything closer than {@code hug} counts even if it is just
     * behind the arc edge.
     */
    public static boolean inSweep(double dx, double dy, double dz, double fx, double fz, double reach, double arcDegrees,
                                  double halfWidth, double below, double above, double hug) {
        return inSweep(dx, dy, dy, dz, fx, fz, reach, arcDegrees, halfWidth, below, above, hug);
    }

    /**
     * Same, with the target's vertical extent: {@code bottomDy}/{@code topDy} = its feet / head minus the attacker's eye.
     * It counts when ANY part of its body is inside the band from {@code below} under the eye to {@code above} over it
     * (Kyle 2026-11-05: a mob one block down in a hole must still be hit).
     */
    public static boolean inSweep(double dx, double bottomDy, double topDy, double dz, double fx, double fz, double reach,
                                  double arcDegrees, double halfWidth, double below, double above, double hug) {
        double len = Math.sqrt(dx * dx + dz * dz);
        double flat = len - halfWidth;
        if (flat > reach || topDy < -below || bottomDy > above) return false;
        if (arcDegrees >= 360) return true;
        double cos = len < 1e-6 ? 1 : (dx * fx + dz * fz) / len;
        double ang = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, cos))));
        return ang <= arcDegrees / 2 || flat <= hug;
    }

    /**
     * How far the vertical band stretches when the attacker looks up or down: the swing follows the view, so looking
     * down at pitch p adds sin(p) * reach below the eye (looking up adds it above). Returns {below, above}.
     */
    public static double[] verticalBand(double pitchDegrees, double reach, double below, double above) {
        double s = Math.sin(Math.toRadians(Math.max(-90, Math.min(90, pitchDegrees))));   // Minecraft: + = looking down
        return new double[]{below + Math.max(0, s) * reach, above + Math.max(0, -s) * reach};
    }

    /** Velocity pushing the target away from the attacker horizontally (falls back to the attacker's facing). */
    public static double[] knockback(double dx, double dz, double fx, double fz, double horizontal, double vertical) {
        double len = Math.sqrt(dx * dx + dz * dz);
        double ux = len < 1e-3 ? fx : dx / len;
        double uz = len < 1e-3 ? fz : dz / len;
        return new double[]{ux * horizontal, vertical, uz * horizontal};
    }

    /**
     * Rough distance a knockback velocity carries a mob: vanilla air drag 0.91 per tick while airborne (gravity 0.08,
     * vertical drag 0.98), then ground friction 0.546 per tick. Used to keep "about 4 blocks" honest in tests.
     */
    public static double knockbackDistance(double horizontal, double vertical) {
        double vy = vertical;
        double y = 0;
        double v = horizontal;
        double dist = 0;
        int t = 0;
        do {
            dist += v;
            v *= 0.91;
            y += vy;
            vy = (vy - 0.08) * 0.98;
            t++;
        } while (y > 0 && t < 100);
        for (int i = 0; i < 40; i++) {
            dist += v;
            v *= 0.546;
        }
        return dist;
    }
}
