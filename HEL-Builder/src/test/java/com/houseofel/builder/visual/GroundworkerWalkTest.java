package com.houseofel.builder.visual;

import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.houseofel.builder.visual.GroundworkerWalk.Gait.*;
import static org.junit.jupiter.api.Assertions.*;

class GroundworkerWalkTest {
    private static final Vector GOAL = new Vector(10, 0, 0);
    private static GroundworkerWalk walk() { return new GroundworkerWalk(0.5, 2); }

    @Test void picksByDistance() {
        assertEquals(NONE, walk().begin(GOAL, 0.4, true));
        assertEquals(TRUDGE, walk().begin(GOAL, 0.4, false), "outside a job even a short move is a trudge");
        for (boolean working : new boolean[]{true, false}) {
            assertEquals(TRUDGE, walk().begin(GOAL, 1.9, working));
            assertEquals(HUSTLE, walk().begin(GOAL, 2.1, working));
            assertEquals(HUSTLE, walk().begin(GOAL, 10, working));
        }
    }

    @Test void keepsTheChoiceForTheWholeMove() {
        var w = walk(); w.begin(GOAL, 10, true);
        for (int i = 0; i < 100; i++) { assertFalse(w.travelled(0.1)); assertEquals(HUSTLE, w.gait()); }
        assertEquals(HUSTLE, w.begin(GOAL, 0.3, true), "a retry to the same place is the same move");
        w.end();
        assertEquals(NONE, w.begin(GOAL, 0.3, true), "a new move chooses again");
        assertEquals(TRUDGE, w.begin(new Vector(12, 0, 0), 1.5, true));
        for (int i = 0; i < 19; i++) assertFalse(w.travelled(0.1));
        assertEquals(TRUDGE, w.gait());
    }

    @Test void aMisjudgedRouteSpeedsUpBeforeTheJobsCallItStuck() {
        var w = walk(); w.begin(GOAL, 1.5, true);
        int ticks = 0;
        while (w.gait() == TRUDGE) { w.travelled(1.0 / 20); ticks++; }
        assertEquals(HUSTLE, w.gait());
        assertTrue(ticks <= 55, "jobs give up after 60 ticks without progress, sped up after " + ticks);
    }

    @Test void distanceStopsAtReachAndFollowsDetours() {
        var from = new Vector(0, 0, 0);
        assertEquals(4.5, GroundworkerWalk.distance(from, null, GOAL, 5.5), 1e-9);
        assertEquals(0, GroundworkerWalk.distance(from, null, new Vector(3, 0, 0), 5.5));
        assertEquals(4.5, GroundworkerWalk.distance(from, List.of(new Vector(5, 0, 0), GOAL), GOAL, 5.5), 1e-9);
        // Straight there is 1 block, but the way in goes round a wall.
        var point = new Vector(6.5, 0, 0);
        var around = List.of(new Vector(0, 0, 8), new Vector(6.5, 0, 8), point);
        assertEquals(17, GroundworkerWalk.distance(from, around, point, 5.5), 1e-9);
    }

    @Test void aBlockHighAboveNeedsMoreGroundThanTheStraightLineSays() {
        var from = new Vector(0.5, 0, 0.5);
        var point = new Vector(4.5, 4.5, 0.5);
        double straight = GroundworkerWalk.distance(from, null, point, 5.5);
        double ground = GroundworkerWalk.distance(from, List.of(new Vector(0.5, 0, 0.5), new Vector(1.5, 0, 0.5), new Vector(2.5, 0, 0.5)), point, 5.5);
        assertTrue(straight < 0.55, "looks like no walk at all: " + straight);
        assertEquals(4 - Math.sqrt(5.5 * 5.5 - 4.5 * 4.5), ground, 1e-9);
    }

    @Test void theRouteDecidesOnceItIsKnownAndThenTheChoiceStays() {
        var w = walk();
        assertEquals(TRUDGE, w.begin(GOAL, 1.5, true));
        assertEquals(HUSTLE, w.settle(6, true));
        assertTrue(w.continues(GOAL));
        assertEquals(HUSTLE, w.begin(GOAL, 0.2, true));
        w.end(); assertFalse(w.continues(GOAL));
    }

    @Test void rejectsBadDistances() {
        assertThrows(IllegalArgumentException.class, () -> new GroundworkerWalk(-1, 2));
        assertThrows(IllegalArgumentException.class, () -> new GroundworkerWalk(3, 2));
        assertThrows(IllegalArgumentException.class, () -> new GroundworkerWalk(0.5, Double.NaN));
    }
}
