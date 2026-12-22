package com.houseofel.weapons.engine;

import com.houseofel.weapons.engine.BubbleRules.Action;
import com.houseofel.weapons.engine.BubbleRules.Stage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BubbleRulesTest {
    private static final double E = 1e-9;

    @Test
    void controls() {
        // tap / short hold = Stream; longer hold = Big Bubble (1.5 s); crouch + hold = Lift; crouched never streams
        assertEquals(Action.STREAM, BubbleRules.action(false, 0, 1500, 250, true));
        assertEquals(Action.STREAM, BubbleRules.action(false, 1499, 1500, 250, true));
        assertEquals(Action.BIG_BUBBLE, BubbleRules.action(false, 1500, 1500, 250, true));
        assertEquals(Action.STREAM, BubbleRules.action(false, 5000, 1500, 250, false), "one Big Bubble at a time: keep streaming");
        assertEquals(Action.NOTHING, BubbleRules.action(true, 0, 1500, 250, true), "crouch + tap: nothing");
        assertEquals(Action.NOTHING, BubbleRules.action(true, 200, 1500, 250, true));
        assertEquals(Action.LIFT, BubbleRules.action(true, 250, 1500, 250, true));
        assertEquals(Action.LIFT, BubbleRules.action(true, 4000, 1500, 250, true), "crouched: never a Big Bubble");
    }

    @Test
    void lather() {
        assertEquals(4, BubbleRules.popDamage(1, 3, 4, 2), E);
        assertEquals(6, BubbleRules.popDamage(2, 3, 4, 2), E);
        assertEquals(8, BubbleRules.popDamage(3, 3, 4, 2), E);
        assertEquals(8, BubbleRules.popDamage(9, 3, 4, 2), E, "capped at 3 stacks");
        assertEquals(1, BubbleRules.addStack(0, 0, 1000, 750, 3));
        assertEquals(1, BubbleRules.addStack(1, 1000, 1500, 750, 3), "machine-gun hits don't stack instantly");
        assertEquals(2, BubbleRules.addStack(1, 1000, 1750, 750, 3));
        assertEquals(3, BubbleRules.addStack(3, 0, 99999, 750, 3));
    }

    @Test
    void slipperyIsCappedAndFlat() {
        assertEquals(1.0, BubbleRules.slipperyExtra(5, 0.2, 3), E);
        assertEquals(3.0, BubbleRules.slipperyExtra(40, 0.2, 3), E, "ducky's Chop doesn't get multiplied");
        assertEquals(0.0, BubbleRules.slipperyExtra(0, 0.2, 3), E);
    }

    @Test
    void bigBubbleStages() {
        assertEquals(0.5, BubbleRules.radius(0, 1500, 0.5, 1.4), E);
        assertEquals(1.4, BubbleRules.radius(5000, 1500, 0.5, 1.4), E);
        assertEquals(Stage.UNFED, BubbleRules.stage(0, 24));
        assertEquals(Stage.PARTLY_FED, BubbleRules.stage(1, 24));
        assertEquals(Stage.FULL, BubbleRules.stage(24, 24));
        assertEquals(0, BubbleRules.spreadCount(0, 24, 6, 24));
        assertEquals(6, BubbleRules.spreadCount(0.0001, 24, 6, 24));
        assertEquals(15, BubbleRules.spreadCount(12, 24, 6, 24));
        assertEquals(24, BubbleRules.spreadCount(30, 24, 6, 24));
    }

    @Test
    void spreadIsAllAround() {
        double[][] d = BubbleRules.spreadDirections(16, 0.5);
        assertEquals(16, d.length);
        double sx = 0, sz = 0;
        for (double[] v : d) {
            assertEquals(1, Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]), 1e-6);
            assertTrue(Math.abs(v[1]) <= 0.5 + E, "flattened toward the horizon");
            sx += v[0];
            sz += v[2];
        }
        assertTrue(Math.abs(sx) < 2 && Math.abs(sz) < 2, "balanced around 360 degrees");
    }

    @Test
    void geometry() {
        assertTrue(BubbleRules.segmentHitsSphere(0, 0, 0, 1, 0, 0, 2, 1.5, 0.5, 0, 0.6));
        assertFalse(BubbleRules.segmentHitsSphere(0, 0, 0, 1, 0, 0, 2, 3.5, 0, 0, 0.6), "beyond the segment's end");
        assertEquals(0, BubbleRules.distanceToBox(0.5, 0.5, 0.5, 0, 0, 0, 1, 1, 1), E);
        assertEquals(1, BubbleRules.distanceToBox(2, 0.5, 0.5, 0, 0, 0, 1, 1, 1), E);
    }

    @Test
    void shield() {
        assertEquals(8, BubbleRules.shieldAfterBubble(7.5, 1, 8), E);
        double[] a = BubbleRules.absorb(3, 5);
        assertEquals(3, a[0], E);
        assertEquals(0, a[1], E);
        a = BubbleRules.absorb(6, 2);
        assertEquals(2, a[0], E);
        assertEquals(4, a[1], E);
    }

    @Test
    void sunsetAndLift() {
        assertTrue(BubbleRules.sunset(12500, 11800, 13800));
        assertFalse(BubbleRules.sunset(6000, 11800, 13800));
        assertTrue(BubbleRules.sunset(24000 * 3 + 12000, 11800, 13800), "full time keeps counting days");
        assertTrue(BubbleRules.inColumn(1, 0, 3, 1.5, 8));
        assertFalse(BubbleRules.inColumn(2, 0, 3, 1.5, 8));
        assertFalse(BubbleRules.inColumn(0, 0, 8.5, 1.5, 8));
    }

    @Test
    void rainDropArcLandsWhereAimed() {
        double g = 0.06;
        for (int ticks : new int[]{4, 11, 17}) {
            double[] v = BubbleRules.arcVelocity(0, 70, 0, 9, 62, -5, ticks, g);
            double x = 0, y = 70, z = 0, vy = v[1];
            for (int k = 0; k < ticks; k++) {
                x += v[0];
                y += vy;
                z += v[2];
                vy -= g;
            }
            assertEquals(9, x, 1e-9);
            assertEquals(62, y, 1e-9);
            assertEquals(-5, z, 1e-9);
        }
    }

    @Test
    void carryCircleGoesRoundInNineAndAHalfSeconds() {
        double step = BubbleRules.orbitStep(1.0, 1.5);
        assertEquals(9.42, 2 * Math.PI / step / 20, 0.01);
        double[] a = BubbleRules.orbitPoint(1.0, 1.5), b = BubbleRules.orbitPoint(1.0 + step, 1.5);
        assertEquals(1.5, Math.hypot(a[0], a[1]), 1e-9);
        assertEquals(1.0 / 20, Math.hypot(b[0] - a[0], b[1] - a[1]), 1e-4);   // 1 block a second
    }

    @Test
    void carriedMobsSpreadEvenlyWithoutCrossing() {
        double third = 2 * Math.PI / 3;
        assertArrayEquals(new double[]{1.0}, BubbleRules.evenSpread(new double[]{1.0}), 1e-9);
        assertArrayEquals(new double[]{0.5, 0.5 + Math.PI}, BubbleRules.evenSpread(new double[]{0.5, 0.6}), 1e-9);
        // the third one is nearer ahead of the first than the second is: it gets the first free place
        assertArrayEquals(new double[]{0, 2 * third, third}, BubbleRules.evenSpread(new double[]{0, 3.0, 1.0}), 1e-9);
        // two in the same spot still get different places
        assertArrayEquals(new double[]{0, third, 2 * third}, BubbleRules.evenSpread(new double[]{0, 0, 0}), 1e-9);
        assertEquals(0, BubbleRules.evenSpread(new double[0]).length);
    }

    @Test
    void carryEasesIntoPlaceTheShortWay() {
        assertEquals(1.1, BubbleRules.easeAngle(1, 2, 0.1), 1e-9);
        assertEquals(2 * Math.PI - 0.1 + 0.02, BubbleRules.easeAngle(2 * Math.PI - 0.1, 0.1, 0.1), 1e-9);   // through 0
        double a = 0;
        for (int i = 0; i < 100; i++) a = BubbleRules.easeAngle(a, 2, 0.08);
        assertEquals(2, a, 0.01);
    }

    @Test
    void carryBobs() {
        assertEquals(0, BubbleRules.bob(0, 2.5, 0, 0.25), 1e-9);
        assertEquals(0.25, BubbleRules.bob(0, 2.5, 0.25, 0.25), 1e-9);
        assertEquals(BubbleRules.bob(7, 2.5, 0.3, 0.25), BubbleRules.bob(57, 2.5, 0.3, 0.25), 1e-9);   // 50 ticks a bob
    }

    @Test
    void aBurstOrStreamNeverPopsWhatItCaught() {
        assertTrue(BubbleRules.freshHit(null, 0, 1000));
        Long last = 0L;
        for (long now = 50; now < 20_000; now += 220) {   // holding fire: every hit restarts the second
            assertFalse(BubbleRules.freshHit(last, now, 1000));
            last = now;
        }
        assertFalse(BubbleRules.freshHit(last, last + 999, 1000));
        assertTrue(BubbleRules.freshHit(last, last + 1000, 1000));
    }

    @Test
    void rideFliesLikeCreative() {
        double side = 0, up = 0;
        for (int i = 0; i < 100; i++) {
            side = BubbleRules.flySide(side, 0.545);
            up = BubbleRules.flyUp(up, 0.375);
        }
        assertEquals(0.545, side, 0.001);
        assertEquals(0.375, up, 0.001);
        for (int i = 0; i < 100; i++) side = BubbleRules.flySide(side, 0);
        assertEquals(0, side);   // stands still, no endless drift
    }

    @Test
    void rideSteersWhereSheLooks() {
        assertArrayEquals(new double[]{0, 1}, BubbleRules.steer(1, 0, 0), 1e-9);      // yaw 0 = south
        assertArrayEquals(new double[]{-1, 0}, BubbleRules.steer(1, 0, 90), 1e-9);    // west
        assertArrayEquals(new double[]{1, 0}, BubbleRules.steer(0, 1, 0), 1e-9);      // left of south = east
        double[] both = BubbleRules.steer(1, 1, 33);
        assertEquals(1, Math.hypot(both[0], both[1]), 1e-9);                          // diagonal is not faster
        assertArrayEquals(new double[]{0, 0}, BubbleRules.steer(0, 0, 50), 1e-9);
    }

    @Test
    void ridePhoneClimbsByLooking() {
        assertEquals(0, BubbleRules.lookClimb(20), 1e-9);
        assertEquals(1, BubbleRules.lookClimb(-60), 1e-9);    // looking up
        assertEquals(-0.5, BubbleRules.lookClimb(45), 1e-9);  // looking down
    }
}
