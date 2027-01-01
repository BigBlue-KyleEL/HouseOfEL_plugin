package com.houseofel.weapons.engine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The right button he still holds when Return to 39 s Ago puts him back (ducky 2027-01-01). */
class GripTest {
    private static boolean ticks(Grip g, int n, boolean raised) {
        boolean over = false;
        for (int i = 0; i < n; i++) over = g.tick(raised);
        return over;
    }

    @Test
    void heldButtonNeverBecomesHis() {
        for (boolean touch : new boolean[]{false, true}) assertFalse(ticks(new Grip(touch), 20 * 60, true));
    }

    @Test
    void lettingGoOnceIsEnoughWithAMouse() {
        Grip g = new Grip(false);
        ticks(g, 30, true);
        g.released();
        assertTrue(g.tick(true));               // pressed again at once: that is a new press
    }

    @Test
    void aGapTheServerMadeIsNoLettingGo() {
        Grip g = new Grip(false);               // another world: his hand is down for a moment, his finger is not
        assertFalse(ticks(g, Grip.LOST - 1, false));
        assertFalse(ticks(g, 5, true));
        assertFalse(ticks(g, Grip.LOST - 1, false));
        assertTrue(g.tick(false));
    }

    @Test
    void touchMayPressAgainByItselfOnce() {
        Grip g = new Grip(true);
        g.released();                           // the item in his hand has changed
        assertFalse(ticks(g, Grip.AGAIN - 1, false));
        assertFalse(ticks(g, 100, true));       // the same finger
        g.released();
        assertTrue(g.tick(true));
        Grip h = new Grip(true);
        h.released();
        assertTrue(ticks(h, Grip.AGAIN, false));
    }
}
