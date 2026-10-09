package com.houseofel.builder.pathfinder;

/**
 * How the road takes a hill, picked in the Pathfinding wizard (Kyle, 2026-10-09; every
 * style). Only the planner reads it: the job builds the plan it was given, so a saved job
 * needs nothing extra.
 */
public enum PathClimb {
    /** Winds along the slope and zig-zags up steep hills; stairs and gentle slopes only. */
    GENTLE("Gentle", "winds round and zig-zags up hills"),
    /** Heads straight for the next point: steep stairs, and ladders up real cliff faces. */
    DIRECT("Direct", "straight up — steep stairs, ladders on cliffs");

    private final String label;
    private final String blurb;

    PathClimb(String label, String blurb) {
        this.label = label;
        this.blurb = blurb;
    }

    public String label() { return label; }

    public String blurb() { return blurb; }

    public GridAStar.Costs costs() {
        return this == DIRECT ? GridAStar.Costs.DIRECT : GridAStar.Costs.GENTLE;
    }

    public HeightProfile.Rules rules() {
        return this == DIRECT ? HeightProfile.Rules.DIRECT : HeightProfile.Rules.DEFAULT;
    }

    public static PathClimb fromAction(String action) {
        for (PathClimb climb : values()) {
            if (climb.name().equalsIgnoreCase(action)) return climb;
        }
        return null;
    }
}
