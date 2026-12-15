package com.houseofel.weapons.engine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChopSwingTest {
    @Test
    void rearsBackHangsThenCrashesDownAccelerating() {
        assertEquals(0, ChopSwing.angle(0), 1e-9, "starts upright");
        assertEquals(-ChopSwing.BACK_DEGREES, ChopSwing.angle(ChopSwing.BACK), 1e-9, "reared back");
        assertEquals(-ChopSwing.BACK_DEGREES, ChopSwing.angle(ChopSwing.BACK + ChopSwing.HANG - 1), 1e-9, "hangs there");
        assertEquals(ChopSwing.DOWN_DEGREES, ChopSwing.angle(ChopSwing.IMPACT), 1e-9, "lands flat in front");
        double last = 0;
        for (int t = ChopSwing.BACK + ChopSwing.HANG + 1; t <= ChopSwing.IMPACT; t++) {
            double step = ChopSwing.angle(t) - ChopSwing.angle(t - 1);
            assertTrue(step > last, "each tick of the fall is faster than the one before");
            last = step;
        }
    }

    @Test
    void bouncesThenRestsThenFades() {
        assertTrue(ChopSwing.angle(ChopSwing.IMPACT + 3) < ChopSwing.DOWN_DEGREES, "bounces off the ground");
        assertEquals(ChopSwing.DOWN_DEGREES, ChopSwing.angle(ChopSwing.IMPACT + 8), 1e-9);
        assertEquals(1, ChopSwing.scale(ChopSwing.IMPACT), 1e-9);
        assertEquals(0, ChopSwing.scale(ChopSwing.END), 1e-9);
    }
}
