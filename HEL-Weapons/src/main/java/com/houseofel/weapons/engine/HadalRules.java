package com.houseofel.weapons.engine;

import java.util.List;

/** Kyle's Hadal Knell: pure rules (kit 2026-10-12/13). Distances in blocks, speeds in blocks a tick. */
public final class HadalRules {
    private HadalRules() {
    }

    /** Tap (held shorter than tapMs) = short throw; hold + release = charged throw, up to max at chargeMs. */
    public static double throwSpeed(long heldMs, long tapMs, long chargeMs, double min, double max) {
        if (heldMs < tapMs) return min;
        return min + (max - min) * charge(heldMs, chargeMs);
    }

    public static double charge(long heldMs, long chargeMs) {
        return chargeMs <= 0 ? 1 : Math.max(0, Math.min(1, heldMs / (double) chargeMs));
    }

    /** Pull speed ramps up the longer the pull is held. */
    public static double pullSpeed(int heldTicks, int rampTicks, double min, double max) {
        double t = rampTicks <= 0 ? 1 : Math.max(0, Math.min(1, heldTicks / (double) rampTicks));
        return min + (max - min) * t;
    }

    /** Impact: grows with charge and fall height, capped (below Narashi's top burst). */
    public static double impact(double charge, double fall, double base, double perCharge, double perBlock, double cap) {
        return Math.min(cap, base + perCharge * Math.max(0, charge) + perBlock * Math.max(0, fall));
    }

    /** Return Strike: grows with pull / flight speed, capped. */
    public static double returnStrike(double speed, double maxSpeed, double base, double cap) {
        double t = maxSpeed <= 0 ? 0 : Math.max(0, Math.min(1, speed / maxSpeed));
        return base + (cap - base) * t;
    }

    /** Length of a chain through points {x, y, z} in order (anchor, bends..., Kyle). */
    public static double length(List<double[]> points) {
        double sum = 0;
        for (int i = 1; i < points.size(); i++) {
            double[] a = points.get(i - 1), b = points.get(i);
            sum += Math.sqrt(sq(a[0] - b[0]) + sq(a[1] - b[1]) + sq(a[2] - b[2]));
        }
        return sum;
    }

    /** Distance from p to the segment a-b. */
    public static double toSegment(double[] p, double[] a, double[] b) {
        double dx = b[0] - a[0], dy = b[1] - a[1], dz = b[2] - a[2];
        double l2 = dx * dx + dy * dy + dz * dz;
        double t = l2 == 0 ? 0 : Math.max(0, Math.min(1, ((p[0] - a[0]) * dx + (p[1] - a[1]) * dy + (p[2] - a[2]) * dz) / l2));
        return Math.sqrt(sq(p[0] - a[0] - dx * t) + sq(p[1] - a[1] - dy * t) + sq(p[2] - a[2] - dz * t));
    }

    private static double sq(double v) {
        return v * v;
    }
}
