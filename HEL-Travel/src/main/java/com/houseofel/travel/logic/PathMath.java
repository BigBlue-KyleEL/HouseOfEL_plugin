package com.houseofel.travel.logic;

/**
 * Easing, angles and the centripetal Catmull-Rom spline the Java camera follows.
 * Centripetal (alpha 0.5) is used because the legs are very unequal (a 40-block lift next to a 500-block glide):
 * uniform Catmull-Rom loops and overshoots there, centripetal does not.
 */
public final class PathMath {
    private PathMath() {}

    /** Sine ease-in-out: 0 to 1 with zero speed at both ends (matches Bedrock's EASE_IN_OUT_SINE). */
    public static double easeInOutSine(double t) {
        t = clamp01(t);
        return -(Math.cos(Math.PI * t) - 1) / 2;
    }

    public static double clamp01(double t) {
        return t < 0 ? 0 : (t > 1 ? 1 : t);
    }

    public static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    /** Wraps an angle into [-180, 180). */
    public static double wrapDegrees(double a) {
        double r = a % 360.0;
        if (r >= 180) r -= 360;
        if (r < -180) r += 360;
        return r;
    }

    /** Angle blend along the shortest arc (so 170 to -170 turns 20 degrees, not 340). */
    public static double lerpAngle(double from, double to, double t) {
        return wrapDegrees(from + wrapDegrees(to - from) * t);
    }

    /** Yaw (Minecraft convention) that looks from a toward b horizontally; fallback when they coincide. */
    public static double yawTowards(Vec3 a, Vec3 b, double fallback) {
        double dx = b.x() - a.x(), dz = b.z() - a.z();
        if (Math.abs(dx) < 1e-6 && Math.abs(dz) < 1e-6) return fallback;
        return wrapDegrees(Math.toDegrees(Math.atan2(-dx, dz)));
    }

    /** Pitch (positive = looking down) from a toward b. */
    public static double pitchTowards(Vec3 a, Vec3 b) {
        double h = a.horizontalDistance(b);
        double dy = a.y() - b.y();
        if (h < 1e-6 && Math.abs(dy) < 1e-6) return 0;
        return Math.toDegrees(Math.atan2(dy, h));
    }

    /**
     * Point on the centripetal Catmull-Rom segment from p1 (u = 0) to p2 (u = 1), with p0/p3 as neighbours.
     * Coincident points are handled (tiny knot spacing instead of a divide by zero).
     */
    public static Vec3 catmullRom(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, double u) {
        u = clamp01(u);
        double t0 = 0;
        double t1 = t0 + knot(p0, p1);
        double t2 = t1 + knot(p1, p2);
        double t3 = t2 + knot(p2, p3);
        double t = t1 + (t2 - t1) * u;
        Vec3 a1 = blend(p0, p1, t0, t1, t);
        Vec3 a2 = blend(p1, p2, t1, t2, t);
        Vec3 a3 = blend(p2, p3, t2, t3, t);
        Vec3 b1 = blend(a1, a2, t0, t2, t);
        Vec3 b2 = blend(a2, a3, t1, t3, t);
        return blend(b1, b2, t1, t2, t);
    }

    private static double knot(Vec3 a, Vec3 b) {
        return Math.max(1e-4, Math.sqrt(a.distance(b)));
    }

    private static Vec3 blend(Vec3 a, Vec3 b, double ta, double tb, double t) {
        double span = tb - ta;
        if (span < 1e-9) return a;
        return a.mul((tb - t) / span).add(b.mul((t - ta) / span));
    }
}
