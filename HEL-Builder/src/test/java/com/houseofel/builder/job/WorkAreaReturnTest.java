package com.houseofel.builder.job;

import com.houseofel.builder.npc.summon.SafeSpotFinder;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A clearing Helper stranded far from the next cell is brought back instead of skipping cells. */
class WorkAreaReturnTest {

    @Test
    void farFromTheCellReturnsOncePerCell() {
        double fortyBlocks = 40.2 * 40.2;   // the live "still 40.2 blocks away"
        assertTrue(WorkAreaReturn.shouldReturn(fortyBlocks, false));
        assertFalse(WorkAreaReturn.shouldReturn(fortyBlocks, true), "only one trip back per cell");
    }

    @Test
    void nearbyBlockedCellsAreStillSkippedNormally() {
        assertFalse(WorkAreaReturn.shouldReturn(13.2 * 13.2, false));
        assertFalse(WorkAreaReturn.shouldReturn(WorkAreaReturn.FAR_DISTANCE * WorkAreaReturn.FAR_DISTANCE, false));
    }

    @Test
    void scaffoldOnlyWhenTheCellIsCloseSideways() {
        // Live: scaffolded at 772,-5067 for cells around x=734 (38 blocks away) — useless.
        assertFalse(WorkAreaReturn.scaffoldCanHelp(772, -5067, 734, -5065, 12.0));
        assertTrue(WorkAreaReturn.scaffoldCanHelp(772, -5067, 770, -5068, 12.0));
    }

    @Test
    void standsBesideTheCellOnSolidGround() {
        // Flat ground: everything at y <= 97 solid, open above. The cell is 734,97,-5065.
        SafeSpotFinder.Probe flat = (x, y, z) -> y <= 97 ? SafeSpotFinder.Kind.SOLID : SafeSpotFinder.Kind.OPEN;
        SafeSpotFinder.Spot spot = WorkAreaReturn.standingSpotFor(734, 97, -5065, flat);
        assertNotNull(spot);
        assertEquals(98, spot.y());
        assertEquals(1, Math.abs(spot.x() - 734) + Math.abs(spot.z() + 5065), "right beside the cell");
    }

    @Test
    void noSafeSpotMeansNoTeleport() {
        SafeSpotFinder.Probe water = (x, y, z) -> SafeSpotFinder.Kind.LIQUID;
        assertNull(WorkAreaReturn.standingSpotFor(734, 97, -5065, water));
    }
}
