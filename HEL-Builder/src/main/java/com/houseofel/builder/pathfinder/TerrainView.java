package com.houseofel.builder.pathfinder;

/**
 * Read-only terrain the planner runs against. Implementations are plain data (sampled
 * columns, or arrays in tests) so planning can run off the main thread.
 */
@FunctionalInterface
public interface TerrainView {

    /** The sampled column, or null when it is unknown (not loaded, outside the border). */
    TerrainColumn column(int x, int z);
}
