package com.houseofel.weapons.engine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VeilStepRulesTest {
    private static final double E = 1e-6;

    @Test
    void dashGoesTheWayOfTheArrow() {
        var f = VeilStepRules.direction(DoubleTap.FORWARD, 90f);   // yaw 90 = looking -x
        assertEquals(-1, f.x(), E);
        assertEquals(0, f.z(), E);
        assertEquals(-1, VeilStepRules.direction(DoubleTap.BACK, 0f).z(), E);   // yaw 0 looks +z
        assertEquals(1, VeilStepRules.direction(DoubleTap.LEFT, 0f).x(), E);    // strafing left goes +x
        assertEquals(-1, VeilStepRules.direction(DoubleTap.RIGHT, 0f).x(), E);
    }

    @Test
    void doubleTap() {
        DoubleTap t = new DoubleTap();
        assertEquals(0, t.update(DoubleTap.FORWARD, 1000, 350));
        assertEquals(0, t.update(0, 1100, 350));
        assertEquals(DoubleTap.FORWARD, t.update(DoubleTap.FORWARD, 1250, 350));
        t.update(0, 1300, 350);
        assertEquals(0, t.update(DoubleTap.FORWARD, 1400, 350), "a third tap starts over");
        t.update(0, 5000, 350);
        assertEquals(0, t.update(DoubleTap.FORWARD, 5100, 350), "walking, stopping, walking on");
        t = new DoubleTap();
        t.update(DoubleTap.LEFT, 1000, 350);
        t.update(DoubleTap.RIGHT, 1100, 350);
        assertEquals(0, t.update(DoubleTap.LEFT, 1200, 350), "strafing side to side");
        t = new DoubleTap();   // joystick: the second flick comes with a little left
        t.update(DoubleTap.FORWARD, 1000, 350);
        t.update(0, 1100, 350);
        assertEquals(DoubleTap.FORWARD, t.update(DoubleTap.FORWARD | DoubleTap.LEFT, 1200, 350));
    }

    @Test
    void oneAirDash() {
        assertTrue(VeilStepRules.allowed(true, true));
        assertTrue(VeilStepRules.allowed(false, false));
        assertFalse(VeilStepRules.allowed(false, true));
    }

    @Test
    void shownSeconds() {
        assertEquals(0, VeilStepRules.shownSeconds(-5));
        assertEquals(5, VeilStepRules.shownSeconds(4001));
        assertEquals(9, VeilStepRules.shownSeconds(60_000));
    }

    @Test
    void perTick() {
        assertEquals(1.75, VeilStepRules.perTick(7, 4), E);
        assertEquals(7, VeilStepRules.perTick(7, 0), E);
    }
}
