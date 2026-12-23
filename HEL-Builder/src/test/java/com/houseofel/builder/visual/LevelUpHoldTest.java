package com.houseofel.builder.visual;

import com.houseofel.builder.visual.LevelUpHold.Step;
import org.junit.jupiter.api.Test;

import static com.houseofel.builder.visual.LevelUpHold.Step.*;
import static org.junit.jupiter.api.Assertions.*;

class LevelUpHoldTest {
    private static final Object JOB = new Object(), OTHER = new Object();
    private static LevelUpHold playing(Object job) {
        var hold = new LevelUpHold(job, 0, 500);
        assertEquals(PLAY, hold.tick(0, job, false, true));
        return hold;
    }

    @Test void waitsForSafety() {
        assertTrue(LevelUpHold.mayStart(true, false, false));
        assertFalse(LevelUpHold.mayStart(false, false, false));
        assertFalse(LevelUpHold.mayStart(true, true, false), "in water or lava");
        assertFalse(LevelUpHold.mayStart(true, false, true), "sealing");
    }

    @Test void stopsHimBeforeTheClipStarts() {
        var hold = new LevelUpHold(JOB, 100, 500);
        for (int t = 100; t < 105; t++) assertEquals(STOPPING, hold.tick(t, JOB, false, false));
        assertEquals(PLAY, hold.tick(105, JOB, false, true));
        assertEquals(HOLDING, hold.tick(106, JOB, false, false), "falling does not end or restart it");
    }

    @Test void startsAnywayWhenHeNeverQuiteStops() {
        var hold = new LevelUpHold(null, 0, 500);
        Step step = STOPPING; int t = 0;
        while (step == STOPPING) step = hold.tick(t++, null, false, false);
        assertEquals(PLAY, step); assertEquals(LevelUpHold.STOP_LIMIT + 1, t);
    }

    @Test void pausingOrCancellingLetsGoAtOnce() {
        assertEquals(CUT, playing(JOB).tick(1, null, false, true));
        assertEquals(CUT, playing(JOB).tick(1, OTHER, false, true));
        assertEquals(CUT, new LevelUpHold(JOB, 0, 500).tick(1, null, false, false), "also while he is still stopping");
    }

    @Test void beingMovedOrFloodedLetsGoAtOnce() { assertEquals(CUT, playing(null).tick(1, null, true, true)); }

    @Test void aJobGivenWhileHeCelebratesWaitsForHim() { assertEquals(HOLDING, playing(null).tick(1, JOB, false, true)); }

    @Test void neverHoldsForever() {
        var hold = playing(JOB);
        assertEquals(HOLDING, hold.tick(500, JOB, false, true));
        assertEquals(STUCK, hold.tick(501, JOB, false, true));
    }

    @Test void withoutTheCustomModelNobodyIsHeld() { assertFalse(HelperVisuals.NONE.holding(null)); }
}
