package com.houseofel.weapons;

import com.houseofel.weapons.engine.PactRules;
import org.bukkit.event.entity.EntityDamageEvent;

/**
 * Reads and lowers an ally's damage on Paper's damage event. Kept apart from the listener so a unit test can drive it
 * with Paper's real {@link EntityDamageEvent} class (its modifier recomputation is the part that is easy to get wrong).
 * <p>
 * "Final damage" here = after armour, enchantments, resistance and blocking, BEFORE absorption hearts: absorption hearts
 * are part of the ally's health pool, so they take their normal part of whatever is left.
 */
@SuppressWarnings("deprecation")   // DamageModifier is deprecated, but it is the only way to read the absorption part
public final class PactDamage {
    private PactDamage() {
    }

    /** The ally's damage after armour etc. and before absorption hearts. */
    public static double finalBeforeAbsorption(EntityDamageEvent event) {
        double fin = event.getFinalDamage();
        if (event.isApplicable(EntityDamageEvent.DamageModifier.ABSORPTION)) {
            fin -= event.getDamage(EntityDamageEvent.DamageModifier.ABSORPTION);   // that modifier is negative
        }
        return Math.max(0, fin);
    }

    /**
     * Lowers the damage (after armour, before absorption) by exactly {@code spared}, by solving for the base damage
     * (Paper recomputes armour etc. from the base, and they are not linear).
     *
     * @return how much it actually went down (equal to {@code spared} within rounding)
     */
    public static double reduce(EntityDamageEvent event, double spared) {
        double before = finalBeforeAbsorption(event);
        double target = Math.max(0, before - spared);
        PactRules.solveBase(base -> {
            event.setDamage(base);
            return finalBeforeAbsorption(event);
        }, event.getDamage(), target);
        return before - finalBeforeAbsorption(event);
    }
}
