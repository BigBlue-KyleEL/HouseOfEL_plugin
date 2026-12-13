package com.houseofel.weapons.engine;

/**
 * Narashi's Sunset Bubbler: the pure rules (no Bukkit), so they can be unit-tested. Kit: Personal Weapons -> Narashi;
 * controls decided by Kyle 2026-12-11 (tap / short hold = Bubble Stream, a longer hold turns the stream into a Big
 * Bubble, crouch + hold = Bubble Lift, no stream and no Big Bubble while crouched).
 */
public final class BubbleRules {
    private BubbleRules() {
    }

    /** What the staff does right now. */
    public enum Action { STREAM, BIG_BUBBLE, LIFT, NOTHING }

    /**
     * The control rule. {@code heldMs}: how long the use input has been held without a break (0 = a tap / swing);
     * {@code bigReady}: she may start a Big Bubble now (none of hers is floating).
     */
    public static Action action(boolean sneaking, long heldMs, long bigAfterMs, long liftAfterMs, boolean bigReady) {
        if (sneaking) return heldMs >= liftAfterMs && heldMs > 0 ? Action.LIFT : Action.NOTHING;
        if (heldMs >= bigAfterMs && bigReady) return Action.BIG_BUBBLE;
        return Action.STREAM;
    }

    // ------------------------------------------------------------------ Lather + Slippery

    /** Lather: a soaped enemy's chain-pop damage, harder with each stack (1..max). */
    public static double popDamage(int stacks, int maxStacks, double base, double perStack) {
        int s = Math.max(1, Math.min(stacks, maxStacks));
        return base + perStack * (s - 1);
    }

    /** Lather: the stack count after one more soaping, at most one new stack per {@code intervalMs}. */
    public static int addStack(int stacks, long lastStackAt, long now, long intervalMs, int maxStacks) {
        if (stacks <= 0) return 1;
        if (now - lastStackAt < intervalMs) return stacks;
        return Math.min(maxStacks, stacks + 1);
    }

    /**
     * Slippery: the extra damage a soaped enemy takes from any player. Flat share of the hit, capped per hit, and it
     * never compounds (one Slippery, whatever the source, whatever the stacks).
     */
    public static double slipperyExtra(double damage, double bonus, double maxExtra) {
        if (damage <= 0 || bonus <= 0) return 0;
        return Math.min(damage * bonus, maxExtra);
    }

    // ------------------------------------------------------------------ Big Bubble

    /** The Big Bubble's radius while it grows: from start to max over growMs. */
    public static double radius(long grownMs, long growMs, double start, double max) {
        if (growMs <= 0) return max;
        double t = Math.max(0, Math.min(1, grownMs / (double) growMs));
        return start + (max - start) * t;
    }

    public enum Stage { UNFED, PARTLY_FED, FULL }

    public static Stage stage(double fed, double fullAt) {
        if (fed <= 0) return Stage.UNFED;
        return fed >= fullAt ? Stage.FULL : Stage.PARTLY_FED;
    }

    /** Partly-fed pop: the 360-degree spread's bubble count, scaling with how much it was fed. */
    public static int spreadCount(double fed, double fullAt, int min, int max) {
        if (fed <= 0 || fullAt <= 0) return 0;
        double t = Math.max(0, Math.min(1, fed / fullAt));
        return (int) Math.round(min + (max - min) * t);
    }

    /**
     * Even directions all around (a Fibonacci sphere, flattened toward the horizon so most fly at enemy height):
     * {@code [i] = {x, y, z}} unit vectors.
     */
    public static double[][] spreadDirections(int n, double flatten) {
        double[][] out = new double[Math.max(0, n)][];
        double golden = Math.PI * (3 - Math.sqrt(5));
        for (int i = 0; i < n; i++) {
            double y = n == 1 ? 0 : 1 - (i / (double) (n - 1)) * 2;
            y *= flatten;
            double r = Math.sqrt(Math.max(0, 1 - y * y));
            double a = golden * i;
            out[i] = new double[]{Math.cos(a) * r, y, Math.sin(a) * r};
        }
        return out;
    }

    /** True when the segment from p (length len along unit d) passes within r of the centre c. */
    public static boolean segmentHitsSphere(double px, double py, double pz, double dx, double dy, double dz, double len,
                                            double cx, double cy, double cz, double r) {
        double ox = cx - px, oy = cy - py, oz = cz - pz;
        double t = Math.max(0, Math.min(len, ox * dx + oy * dy + oz * dz));
        double qx = px + dx * t - cx, qy = py + dy * t - cy, qz = pz + dz * t - cz;
        return qx * qx + qy * qy + qz * qz <= r * r;
    }

    /** Distance from a point to an axis-aligned box (0 inside): Big Bubble touching an enemy. */
    public static double distanceToBox(double x, double y, double z, double minX, double minY, double minZ,
                                       double maxX, double maxY, double maxZ) {
        double dx = Math.max(Math.max(minX - x, 0), x - maxX);
        double dy = Math.max(Math.max(minY - y, 0), y - maxY);
        double dz = Math.max(Math.max(minZ - z, 0), z - maxZ);
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    // ------------------------------------------------------------------ Bubble Shield

    /** The shield after a stream bubble tops it up. */
    public static double shieldAfterBubble(double shield, double perBubble, double max) {
        return Math.min(max, Math.max(0, shield) + perBubble);
    }

    /** {absorbed, left on the shield} for one hit. */
    public static double[] absorb(double shield, double damage) {
        double a = Math.max(0, Math.min(shield, damage));
        return new double[]{a, shield - a};
    }

    // ------------------------------------------------------------------ Sunset Shimmer

    /** In-game sunset: world time (0..24000) inside [from, to]. */
    public static boolean sunset(long worldTime, long from, long to) {
        long t = Math.floorMod(worldTime, 24000L);
        return from <= to ? t >= from && t <= to : t >= from || t <= to;
    }

    // ------------------------------------------------------------------ Bubble Lift

    /** Inside the lift column: horizontally within the radius, from its base up to its top. */
    public static boolean inColumn(double dx, double dz, double dyFromBase, double radius, double height) {
        return dx * dx + dz * dz <= radius * radius && dyFromBase >= -0.5 && dyFromBase <= height;
    }

    /**
     * Bubble Rain (round 2): the per-tick velocity that carries a drop from (sx, sy, sz) to (tx, ty, tz) in exactly
     * {@code ticks} ticks when each tick it moves by its velocity and then loses {@code g} of vertical speed.
     */
    public static double[] arcVelocity(double sx, double sy, double sz, double tx, double ty, double tz, int ticks, double g) {
        int t = Math.max(1, ticks);
        return new double[]{(tx - sx) / t, (ty - sy + g * t * (t - 1) / 2.0) / t, (tz - sz) / t};
    }

    /**
     * Bubble Carry (round 2): turns an angle (degrees) toward a target angle by at most {@code maxStep} degrees, the
     * short way round. Result in [0, 360).
     */
    public static double turnToward(double current, double target, double maxStep) {
        double diff = ((target - current) % 360 + 540) % 360 - 180;   // -180..180
        double step = Math.max(-maxStep, Math.min(maxStep, diff));
        return ((current + step) % 360 + 360) % 360;
    }
}
