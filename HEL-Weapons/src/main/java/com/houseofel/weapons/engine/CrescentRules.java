package com.houseofel.weapons.engine;

import java.util.Collection;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Cleaving Crescent (miriyoku's thrown crescent, Kyle 2026-12-09 "Balanced"): pure rules, no Bukkit, unit tested.
 * <ul>
 *   <li>Flight: straight where she looks, {@code speed} blocks a tick, up to {@code range}; stops at the first target,
 *       solid block or the end of its range.</li>
 *   <li>Burst: a moment after it stops, every target within its radius is hit once ({@link #inBurst}).</li>
 *   <li>Umbra: each mob counts once per throw, the crescent and the burst together ({@link Hits}).</li>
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

    /**
     * Is a target inside the burst? Measured to the nearest point of its body box ({@code min}/{@code max} corners,
     * relative to the stop point), so a big mob counts as soon as any part of it is in reach.
     */
    public static boolean inBurst(double minX, double minY, double minZ, double maxX, double maxY, double maxZ, double radius) {
        double dx = Math.clamp(0, minX, maxX), dy = Math.clamp(0, minY, maxY), dz = Math.clamp(0, minZ, maxZ);
        return dx * dx + dy * dy + dz * dz <= radius * radius;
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

        /** All hits, the crescent's and the burst's. */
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
