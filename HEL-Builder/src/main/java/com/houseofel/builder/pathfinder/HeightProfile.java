package com.houseofel.builder.pathfinder;

/**
 * Turns the ground heights along a planned route into a walkway height for every block,
 * and labels each block PATH, STEPS or BRIDGE. Pure, unit-tested.
 *
 * <p><b>Hard rule</b>: the walkway changes by at most one block between neighbouring route
 * blocks. Within that rule it is solved exactly as a small dynamic program over
 * (route block, walkway height) — a 1,000-block route over 300 heights is well under a
 * million states, so there's no need for a greedy smoother that can paint itself into a
 * corner. Each choice of height costs:
 * <ul>
 *   <li><b>PATH</b> — within {@link Rules#maxCutFill()} of the ground: cost is the blocks of
 *       cut or fill, so the walkway hugs the ground where it can;</li>
 *   <li><b>BRIDGE</b> — over water (shallow or deep, always), or more than the cut/fill limit
 *       above the ground (the ground drops away): a flat per-block cost, plus a little per
 *       block of height so decks stay low;</li>
 *   <li><b>STEPS</b> — more than the cut/fill limit below the ground: the walkway is cut into
 *       a slope too steep to grade. Priced a bit under a dry bridge, so a cliff becomes steps
 *       cut into its top rather than a ramp built out from its foot.</li>
 * </ul>
 * Each height change also costs a little, so the walkway stays level where it can.
 *
 * <p>After solving, a run of {@link Rules#stepRun()} or more consecutive one-block rises (or
 * drops) in the same direction is also STEPS: that is a staircase in practice, while a lone
 * one-block rise can be a slab. Both limits are tuning knobs (spec open question 2: "tune
 * live in Phase 2").
 */
public final class HeightProfile {

    public enum Kind { PATH, STEPS, BRIDGE }

    /** @param maxCutFill largest cut or fill a PATH block may have; @param stepRun climbs in a row that make a staircase */
    public record Rules(int maxCutFill, int stepRun) {
        public static final Rules DEFAULT = new Rules(3, 2);
    }

    public record Result(int[] walkwayY, Kind[] kind) {}

    static final double EARTH_COST = 1.0;
    static final double WATER_BRIDGE_COST = 8.0;
    static final double DRY_BRIDGE_COST = 16.0;
    static final double STEPS_COST = 12.0;
    static final double STEPS_EXTRA_CUT_COST = 1.0;
    static final double DECK_HEIGHT_COST = 0.3;
    static final double CHANGE_COST = 0.6;

    private HeightProfile() {}

    /**
     * @param groundY  ground top per route block
     * @param waterTop water surface per route block, or {@link TerrainColumn#NO_WATER}
     */
    public static Result solve(int[] groundY, int[] waterTop, Rules rules) {
        int n = groundY.length;
        if (n == 0) return new Result(new int[0], new Kind[0]);
        int limit = rules.maxCutFill();

        int lowest = Integer.MAX_VALUE;
        int highest = Integer.MIN_VALUE;
        for (int i = 0; i < n; i++) {
            lowest = Math.min(lowest, groundY[i]);
            highest = Math.max(highest, groundY[i]);
            if (waterTop[i] != TerrainColumn.NO_WATER) highest = Math.max(highest, waterTop[i] + 1);
        }
        // Wide enough that a solution always exists: the walkway can sit on the lowest
        // ground's cut limit or a little above the highest requirement.
        int yMin = lowest - limit;
        int yMax = highest + limit + 2;
        int range = yMax - yMin + 1;

        double[] prev = new double[range];
        double[] cur = new double[range];
        byte[] back = new byte[n * range];
        for (int r = 0; r < range; r++) prev[r] = nodeCost(groundY[0], waterTop[0], yMin + r, limit);

        for (int i = 1; i < n; i++) {
            for (int r = 0; r < range; r++) {
                double here = nodeCost(groundY[i], waterTop[i], yMin + r, limit);
                double best = Double.POSITIVE_INFINITY;
                byte from = 0;
                if (here != Double.POSITIVE_INFINITY) {
                    for (int delta = -1; delta <= 1; delta++) {
                        int pr = r + delta;
                        if (pr < 0 || pr >= range) continue;
                        double c = prev[pr] + (delta == 0 ? 0 : CHANGE_COST);
                        if (c < best) {
                            best = c;
                            from = (byte) delta;
                        }
                    }
                }
                cur[r] = best + here;
                back[i * range + r] = from;
            }
            double[] swap = prev;
            prev = cur;
            cur = swap;
        }

        int bestR = 0;
        for (int r = 1; r < range; r++) {
            if (prev[r] < prev[bestR]) bestR = r;
        }
        int[] walkway = new int[n];
        for (int i = n - 1; i >= 0; i--) {
            walkway[i] = yMin + bestR;
            if (i > 0) bestR += back[i * range + bestR];
        }

        Kind[] kind = new Kind[n];
        for (int i = 0; i < n; i++) {
            int d = walkway[i] - groundY[i];
            if (waterTop[i] != TerrainColumn.NO_WATER || d > limit) kind[i] = Kind.BRIDGE;
            else if (d < -limit) kind[i] = Kind.STEPS;
            else kind[i] = Kind.PATH;
        }
        markStaircases(walkway, kind, rules.stepRun());
        return new Result(walkway, kind);
    }

    static double nodeCost(int ground, int waterTop, int y, int limit) {
        if (waterTop != TerrainColumn.NO_WATER) {
            int minDeck = waterTop + 1;
            return y < minDeck ? Double.POSITIVE_INFINITY : WATER_BRIDGE_COST + DECK_HEIGHT_COST * (y - minDeck);
        }
        int d = y - ground;
        if (d > limit) return DRY_BRIDGE_COST + DECK_HEIGHT_COST * (d - limit - 1);
        if (d < -limit) return STEPS_COST + STEPS_EXTRA_CUT_COST * (-d - limit);
        return EARTH_COST * Math.abs(d);
    }

    /** Runs of same-direction one-block changes of at least {@code stepRun} become STEPS. */
    private static void markStaircases(int[] walkway, Kind[] kind, int stepRun) {
        int n = walkway.length;
        int i = 1;
        while (i < n) {
            int dir = Integer.signum(walkway[i] - walkway[i - 1]);
            if (dir == 0) {
                i++;
                continue;
            }
            int j = i;
            while (j < n && walkway[j] - walkway[j - 1] == dir) j++;
            if (j - i >= stepRun) {
                for (int k = i - 1; k < j; k++) {
                    if (kind[k] == Kind.PATH) kind[k] = Kind.STEPS;
                }
            }
            i = j;
        }
    }
}
