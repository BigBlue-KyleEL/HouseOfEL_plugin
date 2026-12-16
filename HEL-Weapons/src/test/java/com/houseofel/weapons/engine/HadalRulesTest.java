package com.houseofel.weapons.engine;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HadalRulesTest {
    @Test
    void throwAndPull() {
        assertEquals(1, HadalRules.stage(100, 700, 1800), "tap = light");
        assertEquals(2, HadalRules.stage(700, 700, 1800));
        assertEquals(3, HadalRules.stage(5000, 700, 1800), "long hold = far");
        assertEquals(0, HadalRules.marks(0, 700, 1800), 1e-9);
        assertEquals(2, HadalRules.marks(700, 700, 1800), 1e-9, "medium = both chains filled");
        assertEquals(3, HadalRules.marks(9000, 700, 1800), 1e-9, "far = the anchor too");
        assertEquals(0.3, HadalRules.pullSpeed(0, 30, 0.3, 1.6), 1e-9);
        assertEquals(1.6, HadalRules.pullSpeed(60, 30, 0.3, 1.6), 1e-9, "ramps up while held");
    }

    @Test
    void damage() {
        assertEquals(3, HadalRules.impact(0, 0, 3, 4, 0.4, 9), 1e-9);
        assertEquals(9, HadalRules.impact(1, 20, 3, 4, 0.4, 9), 1e-9, "capped");
        assertEquals(2, HadalRules.returnStrike(0, 1.6, 2, 9), 1e-9);
        assertEquals(9, HadalRules.returnStrike(1.6, 1.6, 2, 9), 1e-9, "max-speed slingshot = his biggest hit");
    }

    @Test
    void chainGeometry() {
        assertEquals(10, HadalRules.length(List.of(new double[]{0, 0, 0}, new double[]{6, 0, 0}, new double[]{6, 0, 4})), 1e-9);
        assertEquals(1, HadalRules.toSegment(new double[]{2, 1, 0}, new double[]{0, 0, 0}, new double[]{4, 0, 0}), 1e-9);
        assertEquals(2, HadalRules.toSegment(new double[]{6, 0, 0}, new double[]{0, 0, 0}, new double[]{4, 0, 0}), 1e-9);
    }
}
