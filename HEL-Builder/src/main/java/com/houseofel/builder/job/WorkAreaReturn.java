package com.houseofel.builder.job;

import com.houseofel.builder.npc.summon.SafeSpotFinder;

/**
 * When a clearing Helper is a long way from the next cell and can't find a way there,
 * bring it back to the work area instead of skipping cell after cell.
 *
 * <p>Live 2026-11-21: after a chest drop-off Walter stood ~40 blocks from the next row
 * and skipped 25 cells in a row with "no path found (too far for a blind nudge)", one per
 * second, each one a cell the next pass would have to come back for. Every one of those
 * cells sat in the same far-away row, so one return trip fixes the whole run.
 *
 * <p>Pure logic, so the rules are unit-tested without a world.
 */
final class WorkAreaReturn {

    /** Farther than this from the cell it wants and out of options = lost, not just blocked. */
    static final double FAR_DISTANCE = 24.0;

    private WorkAreaReturn() { }

    /** True when the Helper should be brought back rather than skip this cell (once per cell). */
    static boolean shouldReturn(double distanceSquared, boolean alreadyReturnedForThisCell) {
        return !alreadyReturnedForThisCell && distanceSquared > FAR_DISTANCE * FAR_DISTANCE;
    }

    /**
     * A scaffold column only helps with a VERTICAL gap right where the Helper stands. With
     * the cell far away sideways it just lifts the Helper in place (and teleports it), which
     * is what happened twice in a row before Walter's entity was respawned.
     */
    static boolean scaffoldCanHelp(int helperX, int helperZ, int cellX, int cellZ, double maxHorizontal) {
        double dx = cellX - helperX;
        double dz = cellZ - helperZ;
        return dx * dx + dz * dz <= maxHorizontal * maxHorizontal;
    }

    /** A safe standing spot level with the top of the cell, beside it if possible; null if none. */
    static SafeSpotFinder.Spot standingSpotFor(int cellX, int cellY, int cellZ, SafeSpotFinder.Probe probe) {
        return SafeSpotFinder.find(cellX, cellY + 1, cellZ, probe);
    }
}
