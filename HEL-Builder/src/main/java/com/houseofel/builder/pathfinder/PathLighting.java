package com.houseofel.builder.pathfinder;

/**
 * Lighting picked in the Pathfinding wizard. Phase 1 only stores and reports it; the
 * lamps themselves arrive in Phase 4.
 */
public enum PathLighting {
    OFF("Off"),
    /** Decorative lamps at intervals; dark patches are allowed. */
    SPARSE("Sparse"),
    /** Enough lamps that no block of the road is dark enough to spawn mobs. */
    SPAWN_PROOF("Spawn-proof");

    private final String label;

    PathLighting(String label) {
        this.label = label;
    }

    public String label() { return label; }

    public static PathLighting fromAction(String action) {
        for (PathLighting lighting : values()) {
            if (lighting.name().equalsIgnoreCase(action)) return lighting;
        }
        return null;
    }
}
