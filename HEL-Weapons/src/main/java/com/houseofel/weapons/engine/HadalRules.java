package com.houseofel.weapons.engine;

import java.util.List;

/** Kyle's Hadal Knell: pure rules (kit 2026-10-12/13). Distances in blocks, speeds in blocks a tick. */
public final class HadalRules {
    private HadalRules() {
    }

    /** How hard he throws: 1 light, 2 medium, 3 far (Kyle 2026-12-15: three stages of holding). */
    public static int stage(long heldMs, long mediumMs, long farMs) {
        return heldMs >= farMs ? 3 : heldMs >= mediumMs ? 2 : 1;
    }

    /** The three charge marks (chain, chain, anchor), 0..3: one per throw stage, filling as he holds. */
    public static double marks(long heldMs, long mediumMs, long farMs) {
        double light = mediumMs * 0.4;
        if (heldMs < light) return heldMs / light;
        if (heldMs < mediumMs) return 1 + (heldMs - light) / (mediumMs - light);
        return Math.min(3, 2 + (heldMs - mediumMs) / (double) (farMs - mediumMs));
    }

    /** Pull speed ramps up the longer the pull is held. */
    public static double pullSpeed(int heldTicks, int rampTicks, double min, double max) {
        double t = rampTicks <= 0 ? 1 : Math.max(0, Math.min(1, heldTicks / (double) rampTicks));
        return min + (max - min) * t;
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

    /** Smooth way from {@code from}, starting at {@code push} (distance over the whole way), to rest at {@code to}; k 0..1. */
    public static double glide(double from, double push, double to, double k) {
        double k2 = k * k, k3 = k2 * k;
        return (2 * k3 - 3 * k2 + 1) * from + (k3 - 2 * k2 + k) * push + (3 * k2 - 2 * k3) * to;
    }

    private static double sq(double v) {
        return v * v;
    }
}
