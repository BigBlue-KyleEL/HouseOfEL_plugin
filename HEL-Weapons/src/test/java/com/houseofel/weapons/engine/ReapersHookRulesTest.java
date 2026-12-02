package com.houseofel.weapons.engine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReapersHookRulesTest {
    private static final double E = 1e-6;

    @Test
    void missGetsTheShortCooldown() {
        assertEquals(8000, ReapersHookRules.cooldownMs(ReapersHookRules.Catch.BLOCK, 8000, 2000));
        assertEquals(8000, ReapersHookRules.cooldownMs(ReapersHookRules.Catch.MOB, 8000, 2000));
        assertEquals(8000, ReapersHookRules.cooldownMs(ReapersHookRules.Catch.ALLY, 8000, 2000));
        assertEquals(2000, ReapersHookRules.cooldownMs(ReapersHookRules.Catch.MISS, 8000, 2000));
        assertEquals(1000, ReapersHookRules.cooldownMs(ReapersHookRules.Catch.MISS, 1000, 2000));   // never longer
    }

    @Test
    void reelFullSpeedFarOut() {
        double[] v = ReapersHookRules.reel(20, 0, 0, 1.3, 1.2);
        assertNotNull(v);
        assertEquals(1.3, v[0], E);
        assertEquals(0, v[1], E);
    }

    @Test
    void reelSlowsNearTheEndAndStops() {
        double[] near = ReapersHookRules.reel(0, 0, 1.6, 1.3, 1.2);
        assertNotNull(near);
        assertEquals(ReapersHookRules.MIN_REEL, near[2], E);
        double[] mid = ReapersHookRules.reel(0, 2.2, 0, 1.3, 1.2);
        assertEquals(0.7, mid[1], E);
        assertNull(ReapersHookRules.reel(0, 0, 1.0, 1.3, 1.2));
        assertNull(ReapersHookRules.reel(0, 0, 0, 1.3, 0));
    }

    @Test
    void reelPointsAtTheEnd() {
        double[] v = ReapersHookRules.reel(3, 4, 0, 1.0, 0.5);
        assertEquals(0.6, v[0], E);
        assertEquals(0.8, v[1], E);
        assertTrue(v[2] == 0);
    }

    @Test
    void flownIsCappedAtRange() {
        assertEquals(9, ReapersHookRules.flown(3, 3, 25), E);
        assertEquals(25, ReapersHookRules.flown(20, 3, 25), E);
        assertEquals(0, ReapersHookRules.flown(-1, 3, 25), E);
    }

    @Test
    void hopClearsTheLedge() {
        assertEquals(0, ReapersHookRules.hopVelocity(0, 0.9), E);
        double v2 = ReapersHookRules.hopVelocity(2.0, 0.9);
        assertTrue(ReapersHookRules.peak(v2) >= 2.0);
        assertTrue(ReapersHookRules.peak(v2 - 0.01) < 2.0);
        double v3 = ReapersHookRules.hopVelocity(3.4, 0.9);
        assertTrue(ReapersHookRules.peak(v3) >= 3.4 && v3 > v2);
        assertEquals(0.9, ReapersHookRules.hopVelocity(50, 0.9), E);   // capped
    }

    @Test
    void buttonDigit() {
        assertEquals("h0", ReapersHookRules.code(0));
        assertEquals("h8", ReapersHookRules.code(8000));
        assertEquals("h2", ReapersHookRules.code(1001));
        assertEquals("h9", ReapersHookRules.code(30_000));
    }
}
