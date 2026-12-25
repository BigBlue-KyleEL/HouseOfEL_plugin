package com.houseofel.weapons.engine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The echo of Return to 39 s Ago runs back the way he came (film 6). */
class EchoPathTest {
    private static EchoPath run(int ticks) {
        EchoPath e = new EchoPath();
        for (int i = 0; i < ticks; i++) e.add(i * .28, 64, 0, -90);
        return e;
    }

    @Test
    void hangsInTheBlowThenRunsFasterAndFaster() {
        double was = 0, step = 0;
        for (int k = 0; k < EchoPath.TICKS; k++) {
            double a = EchoPath.ago(k, 0);
            if (k <= EchoPath.BREATH + 7) assertEquals(0, a, 1e-9, "tick " + k);
            else {
                assertTrue(a - was >= step - 1e-9, "tick " + k);
                step = a - was;
            }
            was = a;
        }
        assertTrue(was > 60 && was < 78, "about as far back as the film: " + was);
        assertTrue(EchoPath.ago(30, 1) > EchoPath.ago(30, 0), "the followers are further back");
    }

    @Test
    void followsHisRealWay() {
        EchoPath e = run(200);
        assertEquals(199 * .28, e.at(0).x(), 1e-9);
        assertEquals((199 - 10.5) * .28, e.at(10.5).x(), 1e-9);
        assertFalse(e.stood());
        assertTrue(Double.isFinite(e.at(500).x()));
    }

    @Test
    void stopsAtATeleport() {
        EchoPath e = run(100);
        for (int i = 0; i < 5; i++) e.add(500 + i * .2, 64, 0, 0);
        assertEquals(500, e.at(40).x(), 1e-9);
        assertTrue(e.stood());
    }

    @Test
    void theShortWayRound() {
        EchoPath e = new EchoPath();
        e.add(0, 0, 0, 175);
        e.add(0, 0, 0, -175);
        assertEquals(180, Math.abs(e.at(.5).yaw()), 1e-3);
        assertNull(new EchoPath().at(3));
        assertTrue(new EchoPath().stood());
    }
}
