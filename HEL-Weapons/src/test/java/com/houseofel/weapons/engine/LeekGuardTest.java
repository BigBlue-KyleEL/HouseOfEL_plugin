package com.houseofel.weapons.engine;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static com.houseofel.weapons.engine.LeekClip.*;
import static org.junit.jupiter.api.Assertions.*;

/** The Shift stance's and the guard's rules (ducky's feedback 2). */
class LeekGuardTest {
    /** The clips he goes through, each once. {@code low}, {@code moving}: what he does from tick to tick. */
    private static List<LeekClip> play(LeekLow l, boolean aura, String low, String moving) {
        List<LeekClip> out = new ArrayList<>();
        for (int i = 0; i < low.length(); i++) {
            LeekClip c = l.tick(aura, low.charAt(i) == '1', moving.charAt(i) == '1');
            if (out.isEmpty() || out.getLast() != c) out.add(c);
        }
        return out;
    }

    private static List<LeekClip> list(LeekClip... c) {
        return new ArrayList<>(java.util.Arrays.asList(c));
    }

    @Test
    void downStayAndUp() {
        LeekLow l = new LeekLow();
        assertEquals(list(LEEK_ST_IN, LEEK_ST, LEEK_ST_OUT, null), play(l, false, "1".repeat(30) + "0".repeat(20), "0".repeat(50)));
        assertEquals(LeekLow.At.UP, l.at());
        assertEquals(list(AURA_ST_IN, AURA_ST, AURA_ST_WALK, AURA_ST, AURA_ST_OUT, null),
                play(l, true, "1".repeat(50) + "0".repeat(20), "0".repeat(20) + "1".repeat(15) + "0".repeat(35)));
    }

    @Test
    void aTapIsNoStance() {
        LeekLow l = new LeekLow();
        assertEquals(list(LEEK_ST_IN, null), play(l, false, "111" + "0".repeat(10), "0".repeat(13)));
    }

    @Test
    void walkingInAndOut() {
        LeekLow l = new LeekLow();
        List<LeekClip> c = play(l, false, "1".repeat(20) + "0".repeat(10), "1".repeat(30));
        assertEquals(list(LEEK_ST_IN, LEEK_ST_WALK, null), c);   // he walks off: no getting up on the spot
        assertEquals(list(LEEK_ST_IN, LEEK_ST, LEEK_ST_OUT, LEEK_ST_IN, LEEK_ST),
                play(l, false, "1".repeat(20) + "000" + "1".repeat(20), "0".repeat(43)));
    }

    @Test
    void afterASkillHeIsAlreadyDown() {
        LeekLow l = new LeekLow();
        l.skip(true);
        assertEquals(LEEK_ST, l.tick(false, true, false));
        l.skip(false);
        assertNull(l.tick(false, false, false));
    }

    @Test
    void theFrontHalfLikeAShield() {
        // yaw 0 looks along +z, 90 along -x
        assertTrue(GuardRule.covers(0, 0, 3, 90));
        assertTrue(GuardRule.covers(0, 3, 0.01, 90));
        assertTrue(GuardRule.covers(0, 3, 0, 90));
        assertFalse(GuardRule.covers(0, 3, -0.1, 90));
        assertFalse(GuardRule.covers(0, 0, -3, 90));
        assertTrue(GuardRule.covers(90, -3, 0, 90));
        assertFalse(GuardRule.covers(90, 3, 0, 90));
        assertTrue(GuardRule.covers(-540, 0, -3, 90));
        assertTrue(GuardRule.covers(0, 0, 0, 90));
        assertFalse(GuardRule.covers(0, 3, 1, 45));
    }

    @Test
    void guardClips() {
        assertEquals(GUARD_IN, GuardRule.next(null, false, false, false));
        assertEquals(GUARD_LOW_IN, GuardRule.next(null, false, true, true));
        assertEquals(GUARD_IN, GuardRule.next(GUARD_IN, false, false, true));
        assertEquals(GUARD, GuardRule.next(GUARD_IN, true, false, false));
        assertEquals(GUARD, GuardRule.next(GUARD_HIT, true, false, true));
        assertEquals(GUARD_HIT, GuardRule.next(GUARD_HIT, false, false, false));
        assertEquals(GUARD_SINK, GuardRule.next(GUARD, false, true, false));
        assertEquals(GUARD_SINK, GuardRule.next(GUARD_SINK, false, true, false));
        assertEquals(GUARD_LOW, GuardRule.next(GUARD_SINK, true, true, false));
        assertEquals(GUARD_LOW_WALK, GuardRule.next(GUARD_LOW, false, true, true));
        assertEquals(GUARD_LOW, GuardRule.next(GUARD_LOW_WALK, false, true, false));
        assertEquals(GUARD_RISE, GuardRule.next(GUARD_LOW, false, false, false));
        assertEquals(GUARD_RISE, GuardRule.next(GUARD_RISE, false, false, false));
        assertEquals(GUARD, GuardRule.next(GUARD_RISE, true, false, false));
        assertEquals(GUARD, GuardRule.next(GUARD_LOW_WALK, false, false, true));
        assertEquals(GUARD_RISE, GuardRule.next(GUARD_SINK, false, false, false));
    }

    @Test
    void whatIsWhat() {
        for (LeekClip c : LeekClip.values()) {
            assertEquals(c.name().startsWith("GUARD"), c.guards(), c.name());
            assertEquals(c.name().matches("(LEEK|AURA)_(READY|IDLE|WALK|RUN|ST|ST_IN|ST_OUT|ST_WALK)"), c.carries(), c.name());
            assertEquals(c.name().contains("_ST_") || c.name().endsWith("_ST") || c.name().startsWith("BACK_") || c.name().startsWith("GUARD_LOW") || c == SLASH_THROW, c.low, c.name());
            assertTrue(c.id < 64, "the mark has room for 63");
        }
        assertTrue(SLASH_THROW.holds() && SLASH_THROW.thrown() && PEARL_THROW.thrown());
        assertTrue(GUARD_HIT.holds() && !GUARD_DOWN.holds() && !GUARD_LOW_DOWN.holds() && !GUARD.holds());
    }
}
