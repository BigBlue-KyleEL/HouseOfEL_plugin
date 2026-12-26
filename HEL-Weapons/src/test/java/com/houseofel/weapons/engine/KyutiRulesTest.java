package com.houseofel.weapons.engine;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KyutiRulesTest {
    @Test
    void tapVersusHold() {
        assertEquals(KyutiRules.Press.NONE, KyutiRules.press(100, 250, false), "still deciding");
        assertEquals(KyutiRules.Press.TAP, KyutiRules.press(100, 250, true), "let go early = one gust");
        assertEquals(KyutiRules.Press.HOLD, KyutiRules.press(300, 250, false), "held = Breeze");
        assertEquals(KyutiRules.Press.NONE, KyutiRules.press(900, 250, true), "a hold ending fires no gust");
        assertTrue(KyutiRules.gustReady(null, 0, 300));
        assertFalse(KyutiRules.gustReady(1000L, 1200, 300), "fire-rate cap");
        assertTrue(KyutiRules.gustReady(1000L, 1300, 300));
    }

    @Test
    void cone() {
        // looking along +z, 6 blocks, 60 degrees (30 each side)
        assertTrue(KyutiRules.inCone(0, 0, 5, 0, 0, 1, 6, 60));
        assertFalse(KyutiRules.inCone(0, 0, 7, 0, 0, 1, 6, 60), "too far");
        assertTrue(KyutiRules.inCone(2, 0, 4, 0, 0, 1, 6, 60), "26.6 degrees off: inside");
        assertFalse(KyutiRules.inCone(3, 0, 4, 0, 0, 1, 6, 60), "36.9 degrees off: outside");
        assertFalse(KyutiRules.inCone(0, 0, -3, 0, 0, 1, 6, 60), "behind her");
        assertTrue(KyutiRules.inCone(0.3, 0, -0.3, 0, 0, 1, 6, 60), "right against her counts");
    }

    @Test
    void segmentAndNearest() {
        assertEquals(1, KyutiRules.distToSegment(new double[]{5, 1, 0}, new double[]{0, 0, 0}, new double[]{12, 0, 0}), 1e-9);
        assertEquals(2, KyutiRules.distToSegment(new double[]{14, 0, 0}, new double[]{0, 0, 0}, new double[]{12, 0, 0}), 1e-9);
        assertEquals(List.of(2, 0, 3), KyutiRules.nearest(new double[]{4, 9, 1, 6, 7.5}, 8, 3));
        assertEquals(List.of(1), KyutiRules.nearest(new double[]{20, 3}, 8, 3), "out of range is never picked");
    }

    @Test
    void tossLandsNearTheHeap() {
        double[] v = KyutiRules.tossVelocity(4, 0, 0, 15, 0.08, 0.98, 3);
        // simulate the game: gravity, then drag, each tick
        double x = 0, y = 0, vx = v[0], vy = v[1];
        for (int t = 0; t < 15; t++) {
            x += vx;
            y += vy;
            vy -= 0.08;
            vx *= 0.98;
        }
        assertEquals(4, x, 0.05, "lands at the heap");
        assertEquals(0, y, 0.7, "back to the ground");
        double[] capped = KyutiRules.tossVelocity(100, 0, 0, 2, 0.08, 0.98, 3);
        assertEquals(3, capped[0], 1e-9, "capped");
    }

    @Test
    void gauge() {
        KyutiRules.Gauge g = new KyutiRules.Gauge(100);
        assertEquals(6, g.add(6), 1e-9);
        assertEquals(0, g.move(4, 5, 8), 1e-9, "4 blocks: not yet");
        assertEquals(1, g.move(1.5, 5, 8), 1e-9, "5.5 blocks: +1");
        assertEquals(0, g.move(30, 5, 8), 1e-9, "a teleport doesn't count");
        assertEquals(7, g.shown());
        g.add(500);
        assertTrue(g.full());
        assertEquals(100, g.value(), 1e-9, "clamped");
        assertEquals(2, KyutiRules.healed(18, 20, 6), 1e-9, "overheal not counted");
        assertEquals(0, KyutiRules.healed(0, 20, 6), 1e-9, "the dead aren't healed");
    }

    @Test
    void eyeWaitsForAFight() {
        assertFalse(KyutiRules.eyeFires(true, false, false), "full but no fight: waits at 100");
        assertTrue(KyutiRules.eyeFires(true, true, false));
        assertFalse(KyutiRules.eyeFires(true, true, true), "one at a time");
        assertFalse(KyutiRules.eyeFires(false, true, false));
        assertTrue(KyutiRules.onEdge(5.5, 5, 1.5));
        assertFalse(KyutiRules.onEdge(7, 5, 1.5));
    }

    @Test
    void hudCodes() {
        assertEquals("vffffffffzffn", KyutiRules.gaugeCode(100, 100, false));
        assertEquals("vffffheeezeee", KyutiRules.gaugeCode(45, 100, true), "Eye running = form e");
    }

    @Test
    void skillCodes() {
        assertEquals("a0", KyutiRules.skillCode(0, 0));
        assertEquals("b3", KyutiRules.skillCode(1, 2500));
        assertEquals("c9", KyutiRules.skillCode(2, 20000), "a single digit: 9 until 9 s are left");
    }

    @Test
    void hidden() {
        assertTrue(KyutiRules.herding(KyutiRules.Herding.parse("always"), true, false));
        assertFalse(KyutiRules.herding(KyutiRules.Herding.parse("out-of-combat"), true, false));
        assertTrue(KyutiRules.herding(KyutiRules.Herding.parse("crouch"), true, true));
        assertEquals(KyutiRules.Herding.ALWAYS, KyutiRules.Herding.parse("nonsense"));
        assertTrue(KyutiRules.sheepWalks(8, 12, 2));
        assertFalse(KyutiRules.sheepWalks(1.5, 12, 2), "stops ~2 blocks away");
        assertFalse(KyutiRules.sheepWalks(13, 12, 2));
        assertEquals("LIGHT_BLUE_WOOL", KyutiRules.woolFor("light_blue"));
        for (String yes : new String[]{"OAK_SAPLING", "MANGROVE_PROPAGULE", "WHEAT", "CARROTS", "POTATOES", "BEETROOTS", "MELON_STEM", "PUMPKIN_STEM"})
            assertTrue(KyutiRules.garden(yes), yes);
        for (String no : new String[]{"SUGAR_CANE", "KELP", "BAMBOO", "TORCHFLOWER_CROP", "PITCHER_CROP", "POTTED_OAK_SAPLING", "POPPY", "SUNFLOWER", "STONE", "PINK_PETALS"})
            assertFalse(KyutiRules.garden(no), no);
        assertTrue(KyutiRules.sunset(12500, 12000, 13000));
        assertTrue(KyutiRules.sunset(24000 * 3 + 12100, 12000, 13000), "any day");
        assertFalse(KyutiRules.sunset(6000, 12000, 13000));
        assertEquals(3, KyutiRules.day(24000 * 3 + 5));
    }

    @Test
    void whirlCatchesRoundItsOwnMiddle() {
        assertTrue(KyutiRules.whirled(5.4, 0, 0, 5.5));
        assertTrue(KyutiRules.whirled(3, 1, -4, 5.5));
        assertFalse(KyutiRules.whirled(4, 0, 4, 5.5), "5.7 blocks");
        assertFalse(KyutiRules.whirled(0, 0, -5.6, 5.5), "just behind her: the middle is 5 blocks in front");
        assertFalse(KyutiRules.whirled(1, 9, 0, 5.5), "a storey higher");
    }

    /** Whoever rides begins where they stood and never jumps: no tick is longer than a mob can go. */
    @Test
    void ridesAreSmooth() {
        for (int n : new int[]{1, 6, 20}) for (int slot = 0; slot < n; slot++) for (double r0 : new double[]{.3, 3, 5.4}) {
            double a0 = slot * 360.0 / n - 180;
            double[] last = null;
            double way = 0;
            for (int t = 0; t <= 60; t++) {
                double[] at = KyutiRules.whirl(slot, n, t, a0, r0, 60).offset();
                if (last != null) {
                    double d = Math.sqrt(Math.pow(at[0] - last[0], 2) + Math.pow(at[1] - last[1], 2) + Math.pow(at[2] - last[2], 2));
                    assertTrue(d < 1.6, n + "/" + slot + " tick " + t + ": " + d);
                    way += d;
                } else assertTrue(Math.abs(Math.hypot(at[0], at[2]) - r0) < .3 && at[1] < .1, "starts where it stood");
                last = at;
            }
            assertTrue(last[1] < .3, "set down on the ground: " + last[1]);
            assertTrue(way > 4, "it went round: " + way);
        }
        for (int i = 0; i < 6; i++) {
            double[] last = null;
            for (int t = 0; t <= 150; t++) {
                double[] at = KyutiRules.eye(i, t, i * 60, 5).offset();
                if (last != null) assertTrue(Math.hypot(at[0] - last[0], at[2] - last[2]) < 1.6, "eye tick " + t);
                last = at;
            }
        }
    }

    @Test
    void kiteFliesHighAndInFront() {
        double[] k = KyutiRules.kite(100);
        assertTrue(k[1] > 6 && k[2] > 3 && Math.abs(k[0]) < 3);
        assertTrue(KyutiRules.line(-90, 1) >= 0 && KyutiRules.line(90, 60) % 1000 < 1000);
    }
}
