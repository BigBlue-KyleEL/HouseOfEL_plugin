package com.houseofel.weapons.engine;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Slots 7, 8 and 9 belong to the skill buttons (Kyle 2026-12-09); the scythe is moved out of them. */
class SkillSlotRelocateTest {
    private static final Set<Integer> RESERVED = Set.of(SkillSlot.toIndex(7), SkillSlot.toIndex(8), SkillSlot.toIndex(9));

    @Test
    void slot9IsAPress() {
        // scythe in slot 1 (index 0), tap slot 9 (index 8)
        assertTrue(SkillSlot.isPress(true, true, true, 0, 8, 9));
        // scythe itself in slot 9: never a press
        assertFalse(SkillSlot.isPress(true, true, true, 8, 6, 9));
        // Java players never
        assertFalse(SkillSlot.isPress(true, false, true, 0, 8, 9));
    }

    @Test
    void movesToFirstEmptySlot() {
        boolean[] empty = {false, false, true, false, true, false, false, false, false};
        assertEquals(2, SkillSlot.relocateTarget(empty, RESERVED));
    }

    @Test
    void neverIntoAReservedSlot() {
        // only slots 7-9 are empty: not a target
        boolean[] empty = {false, false, false, false, false, false, true, true, true};
        int t = SkillSlot.relocateTarget(empty, RESERVED);
        assertFalse(RESERVED.contains(t));
        assertEquals(5, t);   // slots 1-6 full: swap with slot 6 (its item goes into the reserved slot, nothing lost)
    }

    @Test
    void everySlotReserved() {
        boolean[] empty = new boolean[9];
        Set<Integer> all = Set.of(0, 1, 2, 3, 4, 5, 6, 7, 8);
        assertEquals(-1, SkillSlot.relocateTarget(empty, all));
    }
}
