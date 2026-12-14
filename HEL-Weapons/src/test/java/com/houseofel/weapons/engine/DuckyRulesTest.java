package com.houseofel.weapons.engine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class DuckyRulesTest {
    @Test
    void threePointNinePerDay() {
        assertEquals(16, DuckyRules.returnHealth(0, 16, 3, 0.9), 1e-9);
        assertEquals(16, DuckyRules.returnHealth(2, 16, 3, 0.9), 1e-9);
        assertEquals(14.4, DuckyRules.returnHealth(3, 16, 3, 0.9), 1e-9, "the .9: 90%");
        assertEquals(-1, DuckyRules.returnHealth(4, 16, 3, 0.9), 1e-9, "none left today");
        assertEquals("3.9", DuckyRules.left(0, 3));
        assertEquals("1.9", DuckyRules.left(2, 3));
        assertEquals("0.9", DuckyRules.left(3, 3));
        assertEquals("0.0", DuckyRules.left(4, 3));
    }

    @Test
    void speedRamp() {
        assertEquals(0, DuckyRules.speedBonus(2, 0.039, 0.59), 1e-9);
        assertEquals(0.039, DuckyRules.speedBonus(3, 0.039, 0.59), 1e-9);
        assertEquals(0.078, DuckyRules.speedBonus(4, 0.039, 0.59), 1e-9);
        assertEquals(0.59, DuckyRules.speedBonus(40, 0.039, 0.59), 1e-9, "capped just under Speed III");
        assertArrayEquals(new double[]{1, 1}, DuckyRules.molotov(0, 0.59, 1, 3.9, 1, 9), 1e-9);
        assertArrayEquals(new double[]{3.9, 9}, DuckyRules.molotov(0.59, 0.59, 1, 3.9, 1, 9), 1e-9);
    }

    @Test
    void chop() {
        assertEquals(0, DuckyRules.chopDamage(0, 39), 1e-9, "no base damage");
        assertEquals(12, DuckyRules.chopDamage(12, 39), 1e-9);
        assertEquals(39, DuckyRules.chopDamage(80, 39), 1e-9);
    }

    @Test
    void mikuPitchesStayInRangeAndVary() {
        java.util.Set<Float> seen = new java.util.HashSet<>();
        for (int r = 0; r < 100; r++) {
            float p = DuckyRules.mikuPitch(r);
            org.junit.jupiter.api.Assertions.assertTrue(p >= 0.5f && p <= 2.0f, "pitch " + p);
            seen.add(p);
        }
        org.junit.jupiter.api.Assertions.assertEquals(DuckyRules.MIKU_SEMITONES.length, seen.size());
        org.junit.jupiter.api.Assertions.assertEquals(1.0f, DuckyRules.mikuPitch(4), 1e-6);   // F#4
    }
}
