package com.houseofel.weapons.engine;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.DoubleUnaryOperator;

/**
 * miriyoku's Pact (skill {@code pact}, SUPPORT; Kyle's decisions 2026-11-06). Pure math, no Bukkit.
 * <ul>
 *   <li><b>Who:</b> Normal form covers the one bound ally at {@code single-share} (25%). While she holds the Eclipse
 *       form, every other real player in range shares the {@code eclipse-pool} (50%) evenly: 1 covered = 50%, 2 = 25%,
 *       5 = 10%, 10 = 5%. In range = same dimension and within {@code range} blocks (0 = no limit). Never herself,
 *       Citizens NPCs or anything that is not a player.</li>
 *   <li><b>Damage:</b> spared = the ally's final damage x share. The ally's final damage drops by the WHOLE spared
 *       amount; she takes spared x {@code damage-taken-share} (half), never going below {@code min-health}. Near the
 *       floor she takes only the room left and spared shrinks to room / damage-taken-share.</li>
 *   <li><b>Umbra:</b> from the full spared amount: spared x {@code umbra-per-hp}, x {@code eclipse-refill-fraction}
 *       in Eclipse Form.</li>
 * </ul>
 */
public final class PactRules {
    /** Smaller than this is not worth a redirect (no pulse, no Umbra, no hurt flash). */
    public static final double MIN_SPARED = 1e-3;

    private PactRules() {
    }

    /** One player the holder could cover, as seen at the moment of a hit. */
    public record Candidate(UUID id, boolean realPlayer, boolean alive, boolean sameWorld, double distanceSq) {
    }

    /** What one redirect does: how much the ally is spared and how much the holder takes. */
    public record Split(double spared, double holderTakes) {
        public static final Split NONE = new Split(0, 0);

        public boolean any() {
            return spared >= MIN_SPARED;
        }
    }

    /** How a hit on the holder is taken: absorption hearts first, then health. */
    public record HolderHit(double newAbsorption, double newHealth) {
    }

    /** Share of one covered ally's damage. Normal form: the single share. Eclipse: the pool split evenly. */
    public static double share(boolean eclipse, int covered, double singleShare, double eclipsePool) {
        if (!eclipse) return clamp01(singleShare);
        if (covered <= 0) return 0;
        return clamp01(eclipsePool) / covered;
    }

    /** Same dimension, and within range (0 or less = no limit). */
    public static boolean inRange(boolean sameWorld, double distanceSq, double range) {
        if (!sameWorld) return false;
        return range <= 0 || distanceSq <= range * range;
    }

    /**
     * Everyone this holder covers right now, with each one's share.
     *
     * @param holder      the scythe holder (never covered)
     * @param eclipseHeld she is HOLDING the Eclipse form (the pool); otherwise only the bound ally
     * @param bound       the bound ally, or null
     */
    public static Map<UUID, Double> coverage(UUID holder, boolean eclipseHeld, UUID bound, Collection<Candidate> candidates,
                                             double range, double singleShare, double eclipsePool) {
        Map<UUID, Double> out = new LinkedHashMap<>();
        if (eclipseHeld) {
            List<Candidate> in = candidates.stream()
                    .filter(c -> !c.id().equals(holder) && c.realPlayer() && c.alive()
                            && inRange(c.sameWorld(), c.distanceSq(), range))
                    .toList();
            double each = share(true, in.size(), singleShare, eclipsePool);
            for (Candidate c : in) out.put(c.id(), each);
            return out;
        }
        if (bound == null || bound.equals(holder)) return out;
        for (Candidate c : candidates) {
            if (c.id().equals(bound) && c.realPlayer() && c.alive() && inRange(c.sameWorld(), c.distanceSq(), range)) {
                out.put(c.id(), share(false, 1, singleShare, eclipsePool));
            }
        }
        return out;
    }

    /**
     * The redirect for one hit.
     *
     * @param finalDamage       the ally's damage after armour, enchantments and effects (before absorption hearts)
     * @param share             this ally's share (0..1)
     * @param holderHealth      her health now
     * @param holderAbsorption  her absorption hearts now
     * @param minHealth         she never goes below this from Pact
     * @param damageTakenShare  how much of the spared amount she takes (0.5 = half)
     */
    public static Split split(double finalDamage, double share, double holderHealth, double holderAbsorption,
                              double minHealth, double damageTakenShare) {
        if (!(finalDamage > 0) || !(share > 0)) return Split.NONE;
        double spared = finalDamage * clamp01(share);
        double taken = Math.max(0, damageTakenShare);
        if (taken == 0) return new Split(spared, 0);   // she takes none of it: no floor to respect
        double room = holderHealth + Math.max(0, holderAbsorption) - minHealth;
        if (!(room > 0)) return Split.NONE;             // at (or under) the floor: nothing is redirected
        double holderTakes = spared * taken;
        if (holderTakes > room) {
            holderTakes = room;
            spared = room / taken;
        }
        return new Split(spared, holderTakes);
    }

    /** Applies her share: absorption hearts first, then health (the floor is already respected by {@link #split}). */
    public static HolderHit hitHolder(double amount, double health, double absorption) {
        double abs = Math.max(0, absorption);
        double fromAbs = Math.min(abs, Math.max(0, amount));
        double fromHealth = Math.max(0, amount) - fromAbs;
        return new HolderHit(abs - fromAbs, Math.max(0, health - fromHealth));
    }

    /** Umbra one redirect earns: from the FULL spared amount, smaller in Eclipse Form. */
    public static double umbraGain(double spared, double umbraPerHp, boolean eclipse, double eclipseRefillFraction) {
        if (!(spared > 0)) return 0;
        return spared * umbraPerHp * (eclipse ? eclipseRefillFraction : 1.0);
    }

    /** Damage causes Pact never redirects (void, /kill, starving...). Case-insensitive. */
    public static boolean excluded(String cause, Set<String> excludedCauses) {
        return cause != null && excludedCauses.contains(cause.toUpperCase(Locale.ROOT));
    }

    /**
     * Finds the BASE damage that makes the event's damage (after armour etc., before absorption) equal {@code target}.
     * Paper recomputes armour, resistance and enchantment reductions from the base whenever the base changes, and those
     * are not linear (armour depends on the hit size), so the base is found by bisection. {@code finalOf} must set the
     * base and return the resulting damage; it is monotonic (more base never means less damage).
     *
     * @return the base to use (already the last value handed to {@code finalOf})
     */
    public static double solveBase(DoubleUnaryOperator finalOf, double currentBase, double target) {
        if (target <= 0) {
            finalOf.applyAsDouble(0);
            return 0;
        }
        double lo = 0, hi = Math.max(0, currentBase);
        double best = hi;
        for (int i = 0; i < 60 && hi - lo > 1e-9; i++) {
            double mid = (lo + hi) / 2;
            double got = finalOf.applyAsDouble(mid);
            if (got > target) hi = mid;
            else {
                lo = mid;
                best = mid;
                if (target - got < 1e-7) break;
            }
        }
        // the closest base from below (never more damage than the target), applied last
        finalOf.applyAsDouble(best);
        return best;
    }

    private static double clamp01(double v) {
        return Math.max(0, Math.min(1, v));
    }
}
