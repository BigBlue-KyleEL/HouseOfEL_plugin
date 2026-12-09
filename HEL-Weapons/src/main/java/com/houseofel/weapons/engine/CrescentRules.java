package com.houseofel.weapons.engine;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntPredicate;

/**
 * Cleaving Crescent (miriyoku's thrown crescent, Kyle 2026-12-09 "Balanced"): pure rules, no Bukkit, unit tested.
 * <ul>
 *   <li>Flight: straight where she looks, {@code speed} blocks a tick, up to {@code range}; stops at the first target,
 *       solid block or the end of its range.</li>
 *   <li>Split: shards land on a circle around the stop point, spread evenly with a little randomness, over a short
 *       window. Each lands on the ground of its own column (the highest solid block within a few blocks down), or
 *       fades if there is none.</li>
 *   <li>Umbra: each mob counts once per throw, however many shards hit it ({@link Hits}).</li>
 *   <li>Eclipse Void Coil: targets within the coil radius are pulled to the stop point over a few ticks, never
 *       upward; bosses are not pulled.</li>
 * </ul>
 */
public final class CrescentRules {
    public static final String TIP_PREFIX = "helcres:";

    private CrescentRules() {
    }

    /** How far the crescent has flown after {@code ticks} ticks, capped at the range. */
    public static double flown(int ticks, double speed, double range) {
        return Math.min(range, Math.max(0, ticks) * speed);
    }

    /** Whether the flight is over at this distance (it reached the end of its range). */
    public static boolean atRangeEnd(double flown, double range) {
        return flown >= range - 1e-6;
    }

    /** One shard: where it lands, relative to the stop point (x, z), and how many ticks after the split. */
    public record Shard(double x, double z, int delayTicks) {
    }

    /**
     * The shards' landing points: {@code count} points on a circle of {@code radius}, evenly spread from a random start
     * angle, each nudged by up to {@code jitter} (0..1) of the gap to its neighbours and pulled in by up to 15% of the
     * radius; landing times spread evenly over {@code windowTicks}.
     */
    public static List<Shard> shards(int count, double radius, double jitter, int windowTicks, Random rnd) {
        List<Shard> out = new ArrayList<>();
        if (count <= 0) return out;
        double gap = 2 * Math.PI / count;
        double start = rnd.nextDouble() * 2 * Math.PI;
        double j = Math.max(0, Math.min(1, jitter));
        for (int i = 0; i < count; i++) {
            double a = start + i * gap + (rnd.nextDouble() - 0.5) * gap * j;
            double r = radius * (1 - 0.15 * j * rnd.nextDouble());
            int delay = count == 1 ? 0 : (int) Math.round((double) i * Math.max(0, windowTicks) / (count - 1));
            out.add(new Shard(Math.cos(a) * r, Math.sin(a) * r, delay));
        }
        return out;
    }

    /**
     * The ground a shard lands on: the highest y in {@code [fromY - maxDown, fromY]} whose block is solid and whose
     * block above is not, or {@code Integer.MIN_VALUE} when there is none (it fades without hitting).
     *
     * @param solid whether the block at that y (in the shard's column) is solid
     */
    public static int groundY(int fromY, int maxDown, IntPredicate solid) {
        for (int y = fromY; y >= fromY - Math.max(0, maxDown); y--) {
            if (solid.test(y) && !solid.test(y + 1)) return y;
        }
        return Integer.MIN_VALUE;
    }

    /** Is a target this far (horizontally) from a shard's landing point inside its hit radius? */
    public static boolean shardHits(double dx, double dz, double hitRadius) {
        return dx * dx + dz * dz <= hitRadius * hitRadius;
    }

    /** Damage after the Eclipse multiplier (Normal form: unchanged). */
    public static double damage(double base, boolean eclipse, double eclipseMultiplier) {
        return eclipse ? base * eclipseMultiplier : base;
    }

    /** Every mob hit in one throw, once each, for the Umbra count. */
    public static final class Hits {
        private final Set<UUID> mobs = new HashSet<>();
        private int hits;

        /** Records a hit; true when this is the first time this mob was hit in this throw. */
        public boolean add(UUID mob) {
            hits++;
            return mobs.add(mob);
        }

        /** Distinct mobs hit (what Umbra counts). */
        public int mobs() {
            return mobs.size();
        }

        /** All hits, the crescent's and every shard's. */
        public int hits() {
            return hits;
        }
    }

    /** Is this entity type a boss that Void Coil never moves (damage still applies)? */
    public static boolean isBoss(String entityType, Collection<String> bosses) {
        return bosses.contains(entityType.toUpperCase(Locale.ROOT));
    }

    /** Is a target this far from the stop point inside the coil? */
    public static boolean inCoil(double dx, double dy, double dz, double radius) {
        return dx * dx + dy * dy + dz * dz <= radius * radius;
    }

    /**
     * One tick of the Void Coil pull, horizontal only: the speed (blocks/tick) that brings a target at offset (dx, dz)
     * from the stop point there in {@code ticksLeft} ticks, capped at {@code maxSpeed}, and zero once it's within
     * {@code arrive}. Never upward: the caller keeps the target's own vertical speed (gravity), capped at 0.
     */
    public static double[] coilStep(double dx, double dz, int ticksLeft, double maxSpeed, double arrive) {
        double d = Math.hypot(dx, dz);
        if (d <= arrive || d < 1e-9) return new double[]{0, 0};
        double s = Math.min(maxSpeed, (d - arrive) / Math.max(1, ticksLeft));
        return new double[]{dx / d * s, dz / d * s};
    }

    /** The hidden-tip code for the button: {@code c} + the seconds left (rounded up, 0 = ready, at most 9). */
    public static String code(long remainingMs) {
        return "c" + VeilStepRules.shownSeconds(remainingMs);
    }
}
