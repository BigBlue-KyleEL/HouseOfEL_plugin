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

    // ------------------------------------------------------------------ Bubble Carry (Narashi 2026-12-22: a circle around her)

    /** How far (radians) the circle turns in one tick at {@code speed} blocks a second along it. */
    public static double orbitStep(double speed, double radius) {
        return speed / Math.max(0.1, radius) / 20.0;
    }

    /** {x, z} from her for an angle (radians) on the circle. */
    public static double[] orbitPoint(double angle, double radius) {
        return new double[]{Math.cos(angle) * radius, Math.sin(angle) * radius};
    }

    /**
     * Even spacing: where on the circle (radians) each carried mob belongs. The first keeps its place; the others keep
     * the order they are in now, so nobody has to cross another one.
     */
    public static double[] evenSpread(double[] offsets) {
        int n = offsets.length;
        double[] out = new double[n];
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) order[i] = i;
        java.util.Arrays.sort(order, java.util.Comparator.comparingDouble(i -> i == 0 ? -1 : wrap(offsets[i] - offsets[0])));
        for (int k = 0; k < n; k++) out[order[k]] = wrap(offsets[0] + k * 2 * Math.PI / n);
        return out;
    }

    /** Moves an angle (radians) a fraction of the way to its target, the short way round. Result in [0, 2 pi). */
    public static double easeAngle(double current, double target, double fraction) {
        double diff = wrap(target - current + Math.PI) - Math.PI;
        return wrap(current + diff * fraction);
    }

    /** Up and down: {@code height} blocks each way, one bob every {@code seconds}; {@code phase} 0..1 = where it starts. */
    public static double bob(long tick, double seconds, double phase, double height) {
        return height * Math.sin(2 * Math.PI * (tick / (20.0 * Math.max(0.1, seconds)) + phase));
    }

    /** The pop rule: a hit does something (catch / pop) only when none of hers hit this mob for {@code delayMs}. */
    public static boolean freshHit(Long lastHit, long now, long delayMs) {
        return lastHit == null || now - lastHit >= delayMs;
    }

    /**
     * How far out there is room: walks outward from {@code min} in steps of {@code step} while {@code free} says a mob fits there.
     * Never less than {@code min}, never more than {@code max}.
     */
    public static double room(java.util.function.DoublePredicate free, double min, double max, double step) {
        double r = min;
        while (r < max - 1e-9) {
            double next = Math.min(max, r + step);
            if (!free.test(next)) return r;
            r = next;
        }
        return max;
    }

    /** The circle draws in fast when something is in the way and opens again slowly. */
    public static double easeRadius(double now, double want) {
        return Math.abs(want - now) < 0.02 ? want : now + (want - now) * (want < now ? 0.3 : 0.06);
    }

    /** 0 to 1, soft at both ends. */
    public static double smooth(double u) {
        double q = Math.clamp(u, 0, 1);
        return q * q * (3 - 2 * q);
    }

    // ------------------------------------------------------------------ Ride bubble (creative flight, Narashi 2026-12-22)

    /** One tick of creative flight sideways: speed runs up and out softly, {@code want} is where it ends up. */
    public static double flySide(double now, double want) {
        return Math.abs(want) < 1e-9 && Math.abs(now) < 0.003 ? 0 : now * 0.91 + want * 0.09;
    }

    /** One tick of creative flight up / down: much crisper. */
    public static double flyUp(double now, double want) {
        return Math.abs(want) < 1e-9 && Math.abs(now) < 0.003 ? 0 : now * 0.6 + want * 0.4;
    }

    /** {x, z}: the way W / S / A / D point for this yaw (degrees), length 0 or 1. */
    public static double[] steer(int forward, int left, double yaw) {
        double a = Math.toRadians(yaw), x = -Math.sin(a) * forward + Math.cos(a) * left, z = Math.cos(a) * forward + Math.sin(a) * left;
        double l = Math.hypot(x, z);
        return l < 1e-6 ? new double[]{0, 0} : new double[]{x / l, z / l};
    }

    /** A phone has no up / down buttons while riding: flying forward and looking far up / down climbs / sinks (-1..1). */
    public static double lookClimb(double pitch) {
        double over = Math.abs(pitch) - 30;
        return over <= 0 ? 0 : -Math.signum(pitch) * Math.min(1, over / 30);
    }

    private static double wrap(double a) {
        double full = 2 * Math.PI, w = a % full;
        return w < 0 ? w + full : w;
    }

    /** Narashi on her ride bubble: the clip for how it moves (blocks a tick) and turns (degrees a tick, + = right). */
    public static String rideClip(double x, double y, double z, boolean sprint, double turning) {
        double side = Math.hypot(x, z);
        if (Math.abs(y) > 0.06 && Math.abs(y) > side * 0.45) return y > 0 ? "ride_climb" : "ride_dive";
        if (side < 0.05) return "ride_idle";
        if (Math.abs(turning) > 2) return turning > 0 ? "ride_right" : "ride_left";
        return sprint ? "ride_fast" : "ride_fly";
    }
}
