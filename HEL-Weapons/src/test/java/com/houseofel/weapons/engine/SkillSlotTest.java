package com.houseofel.weapons.engine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Bedrock skill button through reserved hotbar slot 8 (preview, Kyle 2026-11-06). */
class SkillSlotTest {
    // Bukkit indexes: player slot 1 = index 0, player slot 8 = index 7

    @Test
    void shippedConfig() {
        WeaponSettings s = EngineTest.shipped();
        assertTrue(s.skillBarPreview);
        assertEquals(8, s.skillBarVeilStepSlot);
        assertEquals(250, s.skillBarDebounceMs);
        assertEquals("Veil Step button pressed", s.skillBarVeilStepMessage);
    }

    @Test
    void slotsAreCountedAsThePlayerSeesThem() {
        assertEquals(0, SkillSlot.toIndex(1));
        assertEquals(7, SkillSlot.toIndex(8));
        assertEquals(8, SkillSlot.toIndex(9));
        assertEquals(-1, SkillSlot.toIndex(0));
        assertEquals(-1, SkillSlot.toIndex(10));
    }

    @Test
    void bedrockScytheSwitchingToSlotEightIsAPress() {
        assertTrue(SkillSlot.isPress(true, true, true, 0, 7, 8));
        assertTrue(SkillSlot.isPress(true, true, true, 3, 7, 8), "scythe in any other slot");
    }

    @Test
    void otherSlotsItemsAndPlayersAreUntouched() {
        assertFalse(SkillSlot.isPress(true, true, true, 0, 6, 8), "slot 7");
        assertFalse(SkillSlot.isPress(true, true, true, 0, 8, 8), "slot 9");
        assertFalse(SkillSlot.isPress(true, true, false, 0, 7, 8), "another item in hand");
        assertFalse(SkillSlot.isPress(true, false, true, 0, 7, 8), "a Java player");
        assertFalse(SkillSlot.isPress(false, true, true, 0, 7, 8), "preview off");
        assertFalse(SkillSlot.isPress(true, true, true, 0, 7, 0), "a broken slot setting");
    }

    @Test
    void scytheAlreadyInTheReservedSlotIsLeftAlone() {
        assertFalse(SkillSlot.isPress(true, true, true, 7, 7, 8));
        assertFalse(SkillSlot.isPress(true, true, true, 7, 0, 8), "switching away from it works normally");
    }

    @Test
    void oneTapCountsOnce() {
        SkillSlot.Debounce d = new SkillSlot.Debounce();
        assertEquals(-1L, d.accept(1000, 250), "first press");
        assertNull(d.accept(1100, 250), "a repeat report of the same tap");
        assertNull(d.accept(1249, 250));
        assertEquals(250L, d.accept(1250, 250), "measured from the last COUNTED press");
        assertEquals(2000L, d.accept(3250, 250), "ten slow taps = ten presses");
    }
}
