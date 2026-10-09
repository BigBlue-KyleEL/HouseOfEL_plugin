package com.houseofel.builder.pathfinder;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** One Toil award per block position, however many passes touch it. */
class RoadToilTest {

    private static final int H = 64; // walkway

    @Test
    void grassClearedThenFilledThenPavedCountsOnce() {
        RoadToil toil = new RoadToil(10);
        assertTrue(toil.credit(3, H - 1, H), "pass 1 clears a flower in the fill zone");
        assertFalse(toil.credit(3, H - 1, H), "pass 2 fills the same spot: no second award");
        assertTrue(toil.credit(3, H, H), "pass 3 places the walkway: first change there");
        assertFalse(toil.credit(3, H, H), "remove-then-place on the walkway counts once");
    }

    @Test
    void halfStepSlabAfterACutCountsOnce() {
        RoadToil toil = new RoadToil(1);
        assertTrue(toil.credit(0, H + 1, H), "pass 2 cuts the dirt above the walkway");
        assertFalse(toil.credit(0, H + 1, H), "pass 3's slab goes in the same spot");
    }

    @Test
    void headroomAndTrunksOnlyEverOnePassSoAlwaysCount() {
        RoadToil toil = new RoadToil(1);
        assertTrue(toil.credit(0, H + 3, H));
        assertTrue(toil.credit(0, H + 3, H), "above the overlap rows every change counts");
        assertTrue(toil.credit(0, H + 9, H), "felled trunk high above");
        assertTrue(toil.credit(0, H - 9, H), "deep pillar blocks are only ever placed once");
    }

    @Test
    void raisedBoardwalkDeckAndRailingRowCountsOnce() {
        RoadToil toil = new RoadToil(1);
        assertTrue(toil.credit(0, H + 2, H), "pass 1 clears a flower at deck+1 / railing height");
        assertFalse(toil.credit(0, H + 2, H), "the railing or half-step placed there later doesn't count again");
    }

    @Test
    void columnsAreIndependent() {
        RoadToil toil = new RoadToil(2);
        assertTrue(toil.credit(0, H, H));
        assertTrue(toil.credit(1, H, H));
    }

    @Test
    void aWholeRoadAcrossThreePassesNeverDoubleCounts() {
        // Simulate every change the three passes could make in one fill column.
        RoadToil toil = new RoadToil(1);
        int awards = 0;
        List<Integer> pass1 = List.of(H - 2, H - 1, H, H + 1, H + 2, H + 3); // plants / snow cleared
        List<Integer> pass2 = List.of(H - 3, H - 2, H - 1);                // fill
        List<Integer> pass3 = List.of(H - 1, H, H, H + 1);                // support, remove+place, slab
        for (List<Integer> pass : List.of(pass1, pass2, pass3)) {
            for (int y : pass) if (toil.credit(0, y, H)) awards++;
        }
        long distinct = java.util.stream.Stream.of(pass1, pass2, pass3).flatMap(List::stream).distinct().count();
        assertEquals(distinct, awards, "exactly one award per position changed");
    }

    @Test
    void passDirectionDoesNotMatterOneAwardPerPosition() {
        // Pass 2 walks the work list backwards; credits must still land on each column's own
        // memory, never the column at the same step from the other end.
        int size = 9;
        RoadToil toil = new RoadToil(size);
        int awards = 0;
        for (int pass = 1; pass <= 3; pass++) {
            for (int step = 0; step < size; step++) {
                int column = PassOrder.index(pass, step, size);
                // Every pass changes the walkway row and the row under it in every column.
                if (toil.credit(column, H, H)) awards++;
                if (toil.credit(column, H - 1, H)) awards++;
            }
        }
        assertEquals(2 * size, awards, "two positions per column, each credited once across the three passes");
    }

    @Test
    void aBackwardsPassResumedFromASaveStillRemembersEachColumn() {
        int size = 6;
        RoadToil toil = new RoadToil(size);
        for (int step = 0; step < 3; step++) toil.credit(PassOrder.index(2, step, size), H, H);
        RoadToil restored = RoadToil.decode(toil.encode(), size);
        for (int step = 0; step < size; step++) {
            boolean fresh = restored.credit(PassOrder.index(2, step, size), H, H);
            assertEquals(step >= 3, fresh, "step " + step);
        }
    }

    @Test
    void survivesARestart() {
        RoadToil toil = new RoadToil(5);
        toil.credit(2, H, H);
        RoadToil restored = RoadToil.decode(toil.encode(), 5);
        assertFalse(restored.credit(2, H, H), "remembered across the save file");
        assertTrue(restored.credit(2, H + 1, H));
    }

    @Test
    void aBadSaveStartsFresh() {
        assertTrue(RoadToil.decode("not base64!!", 3).credit(0, H, H));
        assertTrue(RoadToil.decode(new RoadToil(4).encode(), 3).credit(0, H, H), "wrong size");
        assertTrue(RoadToil.decode(null, 3).credit(0, H, H));
    }
}
