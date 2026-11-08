package com.houseofel.weapons.engine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VeilStepRulesTest {
    private static final double E = 1e-6;

    @Test
    void movingWinsOverLook() {
        // moving +x while looking +z (yaw 0)
        var d = VeilStepRules.direction(0.9, 0, 0.2, false, false, false, false, 0f);
        assertEquals(VeilStepRules.Source.MOVING, d.source());
        assertEquals(1, d.x(), E);
        assertEquals(0, d.z(), E);
    }

    @Test
    void standingStillUsesLook() {
        var d = VeilStepRules.direction(0.05, 0.05, 0.2, false, false, false, false, 90f);   // yaw 90 = looking -x
        assertEquals(VeilStepRules.Source.LOOK, d.source());
        assertEquals(-1, d.x(), E);
        assertEquals(0, d.z(), E);
    }

    @Test
    void inputUsedWhenNotMovingYet() {
        // yaw 0 looks +z; strafing left in Minecraft goes +x
        var left = VeilStepRules.direction(0, 0, 0.2, false, false, true, false, 0f);
        assertEquals(VeilStepRules.Source.INPUT, left.source());
        assertEquals(1, left.x(), E);
        var back = VeilStepRules.direction(0, 0, 0.2, false, true, false, false, 0f);
        assertEquals(-1, back.z(), E);
        var diag = VeilStepRules.direction(0, 0, 0.2, true, false, false, true, 0f);   // forward + right
        assertEquals(1, Math.hypot(diag.x(), diag.z()), E);
        assertTrue(diag.x() < 0 && diag.z() > 0);
    }

    @Test
    void oneAirDash() {
        assertTrue(VeilStepRules.allowed(true, true));
        assertTrue(VeilStepRules.allowed(false, false));
        assertFalse(VeilStepRules.allowed(false, true));
    }

    @Test
    void buttonDigit() {
        assertEquals("v0", VeilStepRules.code(0));
        assertEquals("v0", VeilStepRules.code(-5));
        assertEquals("v5", VeilStepRules.code(5000));
        assertEquals("v5", VeilStepRules.code(4001));
        assertEquals("v1", VeilStepRules.code(1));
        assertEquals("v9", VeilStepRules.code(60_000));
    }

    @Test
    void perTick() {
        assertEquals(1.75, VeilStepRules.perTick(7, 4), E);
        assertEquals(7, VeilStepRules.perTick(7, 0), E);
    }
}
