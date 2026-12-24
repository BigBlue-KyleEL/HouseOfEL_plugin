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
    void chainGeometry() {
        assertEquals(10, HadalRules.length(List.of(new double[]{0, 0, 0}, new double[]{6, 0, 0}, new double[]{6, 0, 4})), 1e-9);
        assertEquals(1, HadalRules.toSegment(new double[]{2, 1, 0}, new double[]{0, 0, 0}, new double[]{4, 0, 0}), 1e-9);
        assertEquals(2, HadalRules.toSegment(new double[]{6, 0, 0}, new double[]{0, 0, 0}, new double[]{4, 0, 0}), 1e-9);
    }

    /** The landing beside the anchor: from where he is, at the speed he has, to rest, with no step in between. */
    @Test
    void glide() {
        double from = 3, push = 1.2 * 10, to = 9;
        assertEquals(from, HadalRules.glide(from, push, to, 0), 1e-9);
        assertEquals(to, HadalRules.glide(from, push, to, 1), 1e-9);
        double h = 1e-6;
        assertEquals(push, (HadalRules.glide(from, push, to, h) - from) / h, 1e-3);
        assertEquals(0, (to - HadalRules.glide(from, push, to, 1 - h)) / h, 1e-3);
        double was = from, step = push / 10;
        for (int t = 1; t <= 10; t++) {
            double at = HadalRules.glide(from, push, to, t / 10.0);
            assertEquals(step, at - was, 0.25, "tick " + t);   // the speed never jumps
            step = at - was;
            was = at;
        }
    }
}
