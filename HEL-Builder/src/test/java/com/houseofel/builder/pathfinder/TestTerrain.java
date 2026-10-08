package com.houseofel.builder.pathfinder;

import java.util.HashMap;
import java.util.Map;

/** Flat test terrain at y=64 over a box, with hills, walls and water painted on. Outside the box is unknown. */
final class TestTerrain implements TerrainView {

    private final int minX, minZ, maxX, maxZ;
    private final Map<Long, TerrainColumn> overrides = new HashMap<>();
    private final int baseY;

    TestTerrain(int minX, int minZ, int maxX, int maxZ, int baseY) {
        this.minX = minX;
        this.minZ = minZ;
        this.maxX = maxX;
        this.maxZ = maxZ;
        this.baseY = baseY;
    }

    TestTerrain(int minX, int minZ, int maxX, int maxZ) {
        this(minX, minZ, maxX, maxZ, 64);
    }

    private static long key(int x, int z) {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }

    TestTerrain ground(int x, int z, int y) {
        overrides.put(key(x, z), new TerrainColumn(y, TerrainColumn.NO_WATER, false));
        return this;
    }

    TestTerrain obstacle(int x, int z) {
        overrides.put(key(x, z), new TerrainColumn(baseY, TerrainColumn.NO_WATER, true));
        return this;
    }

    TestTerrain water(int x, int z, int bedY, int waterTop) {
        overrides.put(key(x, z), new TerrainColumn(bedY, waterTop, false));
        return this;
    }

    /** A wall of obstacles along x = wallX from z0 to z1. */
    TestTerrain wallAlongZ(int wallX, int z0, int z1) {
        for (int z = z0; z <= z1; z++) obstacle(wallX, z);
        return this;
    }

    @Override
    public TerrainColumn column(int x, int z) {
        if (x < minX || x > maxX || z < minZ || z > maxZ) return null;
        TerrainColumn override = overrides.get(key(x, z));
        return override != null ? override : new TerrainColumn(baseY, TerrainColumn.NO_WATER, false);
    }
}
