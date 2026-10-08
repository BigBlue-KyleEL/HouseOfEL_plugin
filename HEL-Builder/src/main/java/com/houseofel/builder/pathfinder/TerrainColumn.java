package com.houseofel.builder.pathfinder;

/**
 * What the planner knows about one (x, z) column after sampling.
 *
 * @param groundY  top block of real ground — trees, leaves, plants and water are not ground
 * @param waterTop top water block in the column, or {@link #NO_WATER}
 * @param obstacle something built (or a container/block entity) sits in this column within
 *                 the road's working band, so the road must not cover it
 */
public record TerrainColumn(int groundY, int waterTop, boolean obstacle) {

    public static final int NO_WATER = Integer.MIN_VALUE;

    public boolean isWater() {
        return waterTop != NO_WATER;
    }

    /** The height a traveller is actually at: the water surface over water, else the ground. */
    public int surfaceY() {
        return isWater() ? waterTop : groundY;
    }
}
