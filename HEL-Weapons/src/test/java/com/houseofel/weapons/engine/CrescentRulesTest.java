package com.houseofel.weapons.engine;

import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CrescentRulesTest {
    private static final double E = 1e-6;

    @Test
    void rangeAndStop() {
        assertEquals(6, CrescentRules.flown(5, 1.2, 20), E);
        assertEquals(20, CrescentRules.flown(30, 1.2, 20), E);
        assertEquals(0, CrescentRules.flown(-2, 1.2, 20), E);
        assertFalse(CrescentRules.atRangeEnd(CrescentRules.flown(16, 1.2, 20), 20));   // 19.2 b
        assertTrue(CrescentRules.atRangeEnd(CrescentRules.flown(17, 1.2, 20), 20));    // capped at 20
    }

    @Test
    void burstReachesAnyPartOfABody() {
        // a zombie (0.6 wide, 1.95 high) standing 1.6 below the stop point
        assertTrue(CrescentRules.inBurst(2.9, -1.6, -0.3, 3.5, 0.35, 0.3, 3), "its near side is within 3 blocks");
        assertFalse(CrescentRules.inBurst(3.1, -1.6, -0.3, 3.7, 0.35, 0.3, 3));
        assertTrue(CrescentRules.inBurst(-0.3, -1.6, -0.3, 0.3, 0.35, 0.3, 3), "right where it stops");
        assertFalse(CrescentRules.inBurst(2.5, 2.5, -0.3, 3.1, 4.4, 0.3, 3), "round, not a box");
        assertEquals(8, CrescentRules.damage(8, false, 1.5), E);
        assertEquals(12, CrescentRules.damage(8, true, 1.5), E);
        assertEquals(3, CrescentRules.damage(3, false, 1.5), E);
    }

    @Test
    void umbraCountsEachMobOnce() {
        CrescentRules.Hits hits = new CrescentRules.Hits();
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        assertTrue(hits.add(a));    // the crescent
        assertFalse(hits.add(a));   // the burst on the same mob
        assertFalse(hits.add(a));
        assertTrue(hits.add(b));
        assertEquals(2, hits.mobs());
        assertEquals(4, hits.hits());
    }

    @Test
    void voidCoil() {
        assertTrue(CrescentRules.inCoil(3, 0, 4, 5));
        assertFalse(CrescentRules.inCoil(3, 1, 4, 5));
        Set<String> bosses = Set.of("WITHER", "ENDER_DRAGON", "WARDEN", "ELDER_GUARDIAN");
        assertTrue(CrescentRules.isBoss("warden", bosses));
        assertFalse(CrescentRules.isBoss("ZOMBIE", bosses));
        // 4.5 b out, 10 ticks left, arrive 0.5: 0.4 b/t toward the point
        double[] v = CrescentRules.coilStep(4.5, 0, 10, 0.8, 0.5);
        assertEquals(0.4, v[0], E);
        assertEquals(0, v[1], E);
        // 1 tick left: capped at max speed
        assertEquals(0.8, Math.hypot(CrescentRules.coilStep(0, 4.5, 1, 0.8, 0.5)[0], CrescentRules.coilStep(0, 4.5, 1, 0.8, 0.5)[1]), E);
        // already there
        double[] none = CrescentRules.coilStep(0.3, 0.2, 5, 0.8, 0.5);
        assertEquals(0, none[0], E);
        assertEquals(0, none[1], E);
    }

    @Test
    void buttonDigit() {
        assertEquals("c0", CrescentRules.code(0));
        assertEquals("c7", CrescentRules.code(7000));
        assertEquals("c7", CrescentRules.code(6001));
    }
}
