package com.houseofel.builder.npc.summon;

/**
 * Picks where a summoned Helper stands: a block right beside the player (the four sides
 * first, then the corners), falling back to the player's own spot. A spot is safe when the
 * block below is solid ground and the feet and head blocks are both open air — no liquid,
 * no fire/cactus/magma. Level ground beside the player wins; failing that, one step up,
 * then one step down; only then the player's own spot. Pure logic over a
 * {@link Probe}, so it is unit-tested without a world.
 */
public final class SafeSpotFinder {

    public enum Kind { SOLID, OPEN, LIQUID, HAZARD, BLOCKED }

    @FunctionalInterface
    public interface Probe {
        Kind kindAt(int x, int y, int z);
    }

    public record Spot(int x, int y, int z) { }

    private static final int[][] BESIDE = {
            {1, 0}, {-1, 0}, {0, 1}, {0, -1},
            {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
    private static final int[] HEIGHTS = {0, 1, -1};

    private SafeSpotFinder() { }

    /** Nearest safe standing spot at or beside (px, py, pz) — the player's feet block — or null. */
    public static Spot find(int px, int py, int pz, Probe probe) {
        for (int dy : HEIGHTS) {
            for (int[] column : BESIDE) {
                int x = px + column[0];
                int y = py + dy;
                int z = pz + column[1];
                if (isSafe(x, y, z, probe)) return new Spot(x, y, z);
            }
        }
        return isSafe(px, py, pz, probe) ? new Spot(px, py, pz) : null;
    }

    static boolean isSafe(int x, int y, int z, Probe probe) {
        return probe.kindAt(x, y - 1, z) == Kind.SOLID
                && probe.kindAt(x, y, z) == Kind.OPEN
                && probe.kindAt(x, y + 1, z) == Kind.OPEN;
    }
}
