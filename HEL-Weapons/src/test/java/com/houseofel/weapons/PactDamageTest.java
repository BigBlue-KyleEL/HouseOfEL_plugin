package com.houseofel.weapons;

import com.google.common.base.Function;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageModifier;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pact lowers the ally's FINAL damage (after armour) by exactly the spared amount. Driven through Paper's real
 * EntityDamageEvent class, whose setDamage() recomputes every modifier from the base - the part that is easy to get
 * wrong. The modifier functions are vanilla's formulas (CombatRules.getDamageAfterAbsorb, Resistance, Protection,
 * absorption hearts), set up the way the server builds the event.
 */
@SuppressWarnings({"deprecation", "removal"})
class PactDamageTest {

    /** vanilla armour: damage after armour points + toughness */
    static double afterArmour(double d, double armour, double toughness) {
        double f = 2 + toughness / 4, r = Math.max(armour * 0.2, Math.min(20, armour - d / f));
        return d * (1 - r / 25);
    }

    /** An event as the server would build it, for a hit of {@code base} on an ally with this gear. */
    static EntityDamageEvent event(double base, double armour, double toughness, int resistanceLevel, int protectionEpf,
                                   double absorption) {
        Map<DamageModifier, Function<? super Double, Double>> fn = new EnumMap<>(DamageModifier.class);
        fn.put(DamageModifier.BASE, d -> 0.0);
        fn.put(DamageModifier.ARMOR, d -> -(d - afterArmour(d, armour, toughness)));
        fn.put(DamageModifier.RESISTANCE, d -> -(d * Math.min(1, resistanceLevel * 0.2)));
        fn.put(DamageModifier.MAGIC, d -> -(d * Math.min(20, protectionEpf) / 25.0));
        fn.put(DamageModifier.ABSORPTION, d -> -Math.max(0, Math.min(absorption, d)));
        Map<DamageModifier, Double> mods = new EnumMap<>(DamageModifier.class);
        double remaining = base;
        mods.put(DamageModifier.BASE, base);
        for (DamageModifier m : new DamageModifier[]{DamageModifier.ARMOR, DamageModifier.RESISTANCE,
                DamageModifier.MAGIC, DamageModifier.ABSORPTION}) {
            double v = fn.get(m).apply(remaining);
            mods.put(m, v);
            remaining += v;
        }
        // a stub damage source: the plain constructor builds one from the server's registries, which a test has not got
        org.bukkit.damage.DamageSource source = (org.bukkit.damage.DamageSource) java.lang.reflect.Proxy.newProxyInstance(
                PactDamageTest.class.getClassLoader(), new Class<?>[]{org.bukkit.damage.DamageSource.class},
                (proxy, method, args) -> method.getReturnType() == boolean.class ? false : null);
        return new EntityDamageEvent(null, EntityDamageEvent.DamageCause.ENTITY_ATTACK, source, mods, fn);
    }

    private static void check(EntityDamageEvent e, double share) {
        double before = PactDamage.finalBeforeAbsorption(e);
        double spared = before * share;
        double cut = PactDamage.reduce(e, spared);
        assertEquals(spared, cut, 1e-6, "the whole spared amount comes off");
        assertEquals(before - spared, PactDamage.finalBeforeAbsorption(e), 1e-6);
    }

    @Test
    void noArmour() {
        EntityDamageEvent e = event(8, 0, 0, 0, 0, 0);
        assertEquals(8, PactDamage.finalBeforeAbsorption(e), 1e-9);
        check(e, 0.25);
        assertEquals(6, e.getFinalDamage(), 1e-6);
    }

    @Test
    void ironArmour() {
        check(event(8, 15, 0, 0, 0, 0), 0.25);
    }

    @Test
    void fullNetheriteWithProtectionAndResistance() {
        EntityDamageEvent e = event(14, 20, 12, 1, 16, 0);
        double before = PactDamage.finalBeforeAbsorption(e);
        assertTrue(before < 14 * 0.5, "armour etc. really did take a lot off first: " + before);
        check(e, 0.25);
    }

    @Test
    void absorptionHeartsStillTakeTheirPartAfterward() {
        // 10 base, no armour, 4 absorption hearts: 10 -> 7.5 after Pact; absorption soaks 4, 3.5 reaches health
        EntityDamageEvent e = event(10, 0, 0, 0, 0, 4);
        assertEquals(10, PactDamage.finalBeforeAbsorption(e), 1e-9, "absorption is not part of 'final' for Pact");
        check(e, 0.25);
        assertEquals(-4, e.getDamage(DamageModifier.ABSORPTION), 1e-6);
        assertEquals(3.5, e.getFinalDamage(), 1e-6);
    }

    @Test
    void eclipseSplitsAndTheFloorCase() {
        check(event(6, 15, 0, 0, 0, 0), 0.5);     // Eclipse, 1 covered
        check(event(6, 15, 0, 0, 0, 0), 0.05);    // Eclipse, 10 covered
        EntityDamageEvent e = event(9, 7, 0, 0, 0, 0);
        double cut = PactDamage.reduce(e, 0.4);   // a floor-limited redirect: any amount, not a share
        assertEquals(0.4, cut, 1e-6);
    }
}
