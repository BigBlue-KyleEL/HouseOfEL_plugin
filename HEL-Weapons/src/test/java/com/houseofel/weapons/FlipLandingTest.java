package com.houseofel.weapons;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Reaper's Hook, the flip over a ledge: when her legs are her own again (Kyle 2026-12-24). */
class FlipLandingTest {
    @Test
    void letsGoWhenSheIsDownAndMoves() {
        assertFalse(ThirdPerson.flipOver(12, true, true, true), "upside down until 12");
        assertTrue(ThirdPerson.flipOver(13, true, true, false), "a direction key");
        assertFalse(ThirdPerson.flipOver(15, true, false, true), "only rolling on: the landing shows");
        assertTrue(ThirdPerson.flipOver(16, true, false, true), "sliding without a key");
        assertFalse(ThirdPerson.flipOver(20, true, false, false), "standing still: it plays out");
    }

    @Test
    void doesNotLandInMidAir() {
        assertFalse(ThirdPerson.flipOver(15, false, true, true));
        assertTrue(ThirdPerson.flipOver(16, false, false, false));
    }
}
