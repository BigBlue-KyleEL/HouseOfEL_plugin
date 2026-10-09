package com.houseofel.builder.pathfinder;

import java.util.Base64;

/**
 * Makes sure each block position of a road earns Toil at most once, across all three
 * passes and across restarts. Pure, unit-tested.
 *
 * <p>The road job credits Toil exactly the way Landscaping does — one award per actual
 * block change, cleared or placed — but its passes overlap in a narrow band: Pass 1 may
 * clear grass where Pass 2 then fills, and Pass 3 replaces the walkway block and lays a
 * half-step slab just above it. Those overlaps can only happen in the rows from
 * {@link #ROWS_BELOW} under the walkway up to one above it. Everywhere else only one pass
 * ever touches a position (Pass 1 headroom and felled trunks; Pass 2 cuts above the
 * walkway, which Pass 1 left because they were ground).
 *
 * <p>So each road column keeps a 7-bit mask of those rows. The first change in a row
 * earns Toil and sets the bit; later changes there earn nothing — including the
 * remove-then-place Pass 3 does on the walkway block, which counts once. The mask is a
 * byte per column, saved with the job as Base64 (about 11 KB for a 1,000-block, 7-wide road).
 */
public final class RoadToil {

    /** Deepest fill row, matching the job's fill limit. */
    public static final int ROWS_BELOW = 5;
    private static final int ROWS = ROWS_BELOW + 2; // walkway-5 .. walkway+1

    private final byte[] touched;

    public RoadToil(int columns) {
        this.touched = new byte[columns];
    }

    private RoadToil(byte[] touched) {
        this.touched = touched;
    }

    /**
     * Records a change at height {@code y} in column {@code cell} and says whether it earns
     * Toil: always outside the overlap rows, only the first time inside them.
     */
    public boolean credit(int cell, int y, int walkwayY) {
        int row = y - (walkwayY - ROWS_BELOW);
        if (row < 0 || row >= ROWS) return true;
        int bit = 1 << row;
        if ((touched[cell] & bit) != 0) return false;
        touched[cell] |= (byte) bit;
        return true;
    }

    public String encode() {
        return Base64.getEncoder().encodeToString(touched);
    }

    /** Restores a saved mask; a missing or wrong-size one starts fresh (a little Toil may be re-earned). */
    public static RoadToil decode(String saved, int columns) {
        if (saved != null) {
            try {
                byte[] bytes = Base64.getDecoder().decode(saved);
                if (bytes.length == columns) return new RoadToil(bytes);
            } catch (IllegalArgumentException ignored) {
                // Fall through to a fresh mask.
            }
        }
        return new RoadToil(columns);
    }
}
