package com.houseofel.weapons.engine;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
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
    void shardCircle() {
        List<CrescentRules.Shard> s = CrescentRules.shards(5, 3, 0.3, 6, new Random(7));
        assertEquals(5, s.size());
        for (CrescentRules.Shard sh : s) {
            double r = Math.hypot(sh.x(), sh.z());
            assertTrue(r <= 3 + E && r >= 3 * (1 - 0.15 * 0.3) - E, "radius " + r);
        }
        assertEquals(0, s.get(0).delayTicks());
        assertEquals(6, s.get(4).delayTicks());
        // spread around the circle: consecutive angles about 72 degrees apart (with jitter at most +-0.3 of a gap)
        for (int i = 1; i < 5; i++) {
            double a0 = Math.atan2(s.get(i - 1).z(), s.get(i - 1).x()), a1 = Math.atan2(s.get(i).z(), s.get(i).x());
            double gap = Math.toDegrees(Math.atan2(Math.sin(a1 - a0), Math.cos(a1 - a0)));
            assertTrue(gap > 72 * 0.69 && gap < 72 * 1.31, "gap " + gap);
        }
        assertTrue(CrescentRules.shards(0, 3, 0.3, 6, new Random()).isEmpty());
    }

    @Test
    void groundFinding() {
        // solid at y <= 60 (flat ground): highest solid with air above is 60
        assertEquals(60, CrescentRules.groundY(64, 6, y -> y <= 60));
        // stopped in mid-air 10 blocks up: nothing within 6 down -> fades
        assertEquals(Integer.MIN_VALUE, CrescentRules.groundY(70, 6, y -> y <= 60));
        // a ledge at 66 under the start, more ground at 60: the highest wins
        assertEquals(66, CrescentRules.groundY(68, 6, y -> y == 66 || y <= 60));
        // starting inside a solid block with solid above (a wall): the first top surface below the start counts
        assertEquals(62, CrescentRules.groundY(64, 6, y -> y <= 62 || y >= 64));
    }

    @Test
    void shardHitRadiusAndDamage() {
        assertTrue(CrescentRules.shardHits(0.6, 0.6, 1.0));
        assertFalse(CrescentRules.shardHits(0.8, 0.8, 1.0));
        assertEquals(8, CrescentRules.damage(8, false, 1.5), E);
        assertEquals(12, CrescentRules.damage(8, true, 1.5), E);
        assertEquals(3, CrescentRules.damage(3, true, 1.0), E);
    }

    @Test
    void umbraCountsEachMobOnce() {
        CrescentRules.Hits hits = new CrescentRules.Hits();
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        assertTrue(hits.add(a));    // the crescent
        assertFalse(hits.add(a));   // a shard on the same mob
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
