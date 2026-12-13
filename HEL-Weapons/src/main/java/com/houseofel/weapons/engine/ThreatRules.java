package com.houseofel.weapons.engine;

import java.util.Map;
import java.util.UUID;

/**
 * The threat / aggro rules (Masterfile Section 3.A, confirmed 2026-10-12/13), no Bukkit, unit-tested:
 * Utility / Support / Control / Tank actions add to a player's threat for the current fight; Damage doesn't. Past the
 * threshold enemies switch to that player at once, with no decay inside the fight, and among players past it the
 * HIGHEST counter wins. Enemy archetypes weigh counters differently: {@code holder} enemies count Control + Tank
 * (they stay on tanks), {@code diver} enemies count Support + Utility (they dive for supports), {@code any} counts all.
 * Ship's Bell is an override outside these rules (a forced target for a few seconds).
 */
public final class ThreatRules {
    private ThreatRules() {
    }

    public enum Archetype { ANY, HOLDER, DIVER }

    /** Does this tag raise threat? */
    public static boolean raises(SkillTag tag) {
        return tag != SkillTag.DAMAGE;
    }

    /** The counter an archetype looks at. */
    public static int weight(Map<SkillTag, Integer> counters, Archetype a) {
        int sup = counters.getOrDefault(SkillTag.SUPPORT, 0) + counters.getOrDefault(SkillTag.UTILITY, 0);
        int tank = counters.getOrDefault(SkillTag.CONTROL, 0) + counters.getOrDefault(SkillTag.TANK, 0);
        return switch (a) {
            case ANY -> sup + tank;
            case HOLDER -> tank;
            case DIVER -> sup;
        };
    }

    /**
     * Who an enemy of this archetype should target among the candidate players (their counters), or null to leave
     * the enemy's own choice alone: only players whose TOTAL threat crossed the threshold count; the highest weight
     * for the archetype wins, ties broken by total threat. A holder / diver with nobody of its kind past the
     * threshold falls back to the highest total.
     */
    public static UUID pick(Map<UUID, Map<SkillTag, Integer>> candidates, Archetype a, int threshold) {
        UUID best = null;
        int bestWeight = -1, bestTotal = -1;
        for (var e : candidates.entrySet()) {
            int total = weight(e.getValue(), Archetype.ANY);
            if (total < threshold) continue;
            int w = weight(e.getValue(), a);
            if (w > bestWeight || (w == bestWeight && total > bestTotal)) {
                best = e.getKey();
                bestWeight = w;
                bestTotal = total;
            }
        }
        if (best != null && bestWeight == 0 && a != Archetype.ANY) return pick(candidates, Archetype.ANY, threshold);
        return best;
    }
}
