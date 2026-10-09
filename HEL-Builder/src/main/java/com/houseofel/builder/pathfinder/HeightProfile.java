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
 *
 * <p><b>Ladders</b> (Direct climb only, {@link Rules#ladderMax()} &gt; 1): between two route
 * blocks that share a side, the walkway may also jump 2 to {@code ladderMax} blocks — a
 * ladder up the face of the higher block. Only where that face is real ground (the higher
 * block is cut or level, never filled or bridged) and neither block is water or spans a
 * drop; and at least {@link Rules#landing()} ordinary route blocks lie between two ladders,
 * so a tall cliff is climbed in flights with a landing notched in between.
 */
public final class HeightProfile {

    public enum Kind { PATH, STEPS, BRIDGE }

    /**
     * @param maxCutFill largest cut or fill a PATH block may have
     * @param stepRun    climbs in a row that make a staircase
     * @param ladderMax  tallest ladder between two route blocks (0 = no ladders)
     * @param landing    route blocks between two ladders
     */
    public record Rules(int maxCutFill, int stepRun, int ladderMax, int landing) {
        public static final Rules DEFAULT = new Rules(3, 2);
        public static final Rules DIRECT = new Rules(3, 2, 8, 2);

        public Rules(int maxCutFill, int stepRun) {
            this(maxCutFill, stepRun, 0, 0);
        }
    }

    public record Result(int[] walkwayY, Kind[] kind) {}

    static final double EARTH_COST = 1.0;
    static final double WATER_BRIDGE_COST = 8.0;
    static final double DRY_BRIDGE_COST = 16.0;
    static final double STEPS_COST = 12.0;
    static final double STEPS_EXTRA_CUT_COST = 1.0;
    static final double DECK_HEIGHT_COST = 0.3;
    static final double CHANGE_COST = 0.6;
    static final double LADDER_COST = 6.0;
    static final double LADDER_PER_BLOCK = 0.5;

    private HeightProfile() {}

    /**
     * @param groundY  ground top per route block
     * @param waterTop water surface per route block, or {@link TerrainColumn#NO_WATER}
     */
    public static Result solve(int[] groundY, int[] waterTop, Rules rules) {
        return solve(groundY, waterTop, rules, null);
    }

    /**
     * @param sideBySide per route block: true when it shares a side with the one before
     *                   (a ladder needs a face to hang on); null = no ladders
     */
    public static Result solve(int[] groundY, int[] waterTop, Rules rules, boolean[] sideBySide) {
        return solve(groundY, waterTop, rules, sideBySide, null);
    }

    /** Marks a route block whose walkway is free; anything else in {@code pinned} is a fixed walkway. */
    public static final int FREE = Integer.MIN_VALUE;
    /**
     * Marks a point clicked on the ground: its walkway stays on the ground (within the fill
     * limit, or over water) — so a road isn't "planned" to an air point by starting it as a
     * tall bridge right where the player marked the ground.
     */
    public static final int GROUNDED = Integer.MIN_VALUE + 1;

    /**
     * @param pinned per route block, a walkway height it must have (an air point, Phase B), or
     *               {@link #FREE}; null = none. Null result when the pins can't be met — the
     *               walkway can't climb or drop fast enough between them.
     */
    public static Result solve(int[] groundY, int[] waterTop, Rules rules, boolean[] sideBySide, int[] pinned) {
        int n = groundY.length;
        if (n == 0) return new Result(new int[0], new Kind[0]);
        int limit = rules.maxCutFill();
        boolean ladders = rules.ladderMax() > 1 && sideBySide != null;
        // Layer = route blocks since the last ladder, capped at the landing length.
        int landing = ladders ? Math.max(0, rules.landing()) : 0;
        int layers = landing + 1;

        int lowest = Integer.MAX_VALUE;
        int highest = Integer.MIN_VALUE;
        for (int i = 0; i < n; i++) {
            lowest = Math.min(lowest, groundY[i]);
            highest = Math.max(highest, groundY[i]);
            if (waterTop[i] != TerrainColumn.NO_WATER) highest = Math.max(highest, waterTop[i] + 1);
            if (pinned != null && pinned[i] != FREE && pinned[i] != GROUNDED) {
                lowest = Math.min(lowest, pinned[i] + limit);
                highest = Math.max(highest, pinned[i]);
            }
        }
        // Wide enough that a solution always exists: the walkway can sit on the lowest
        // ground's cut limit or a little above the highest requirement.
        int yMin = lowest - limit;
        int yMax = highest + limit + 2;
        int range = yMax - yMin + 1;

        double[] prev = new double[layers * range];
        double[] cur = new double[layers * range];
        byte[] backDelta = new byte[n * layers * range];
        byte[] backLayer = new byte[n * layers * range];
        java.util.Arrays.fill(prev, Double.POSITIVE_INFINITY);
        for (int r = 0; r < range; r++) prev[landing * range + r] = pinnedCost(groundY, waterTop, pinned, 0, yMin + r, limit);

        for (int i = 1; i < n; i++) {
            java.util.Arrays.fill(cur, Double.POSITIVE_INFINITY);
            for (int r = 0; r < range; r++) {
                double here = pinnedCost(groundY, waterTop, pinned, i, yMin + r, limit);
                if (here == Double.POSITIVE_INFINITY) continue;
                for (int s = 0; s < layers; s++) {
                    double best = Double.POSITIVE_INFINITY;
                    int fromDelta = 0;
                    int fromLayer = s;
                    // An ordinary step (walkway ±1): from layer s - 1, or staying at the cap.
                    int[] from = landing == 0 ? new int[]{0} : s == landing ? new int[]{s - 1, s} : new int[]{s - 1};
                    for (int ps : from) {
                        if (ps < 0) continue;
                        for (int delta = -1; delta <= 1; delta++) {
                            int pr = r + delta;
                            if (pr < 0 || pr >= range) continue;
                            double c = prev[ps * range + pr] + (delta == 0 ? 0 : CHANGE_COST);
                            if (c < best) {
                                best = c;
                                fromDelta = delta;
                                fromLayer = ps;
                            }
                        }
                    }
                    // A ladder lands on layer 0, from a block that has had its landing.
                    if (ladders && s == 0 && sideBySide[i]) {
                        for (int delta = -rules.ladderMax(); delta <= rules.ladderMax(); delta++) {
                            if (Math.abs(delta) < 2) continue;
                            int pr = r + delta;
                            if (pr < 0 || pr >= range) continue;
                            if (!ladderFits(groundY, waterTop, i, yMin + pr, yMin + r, limit)) continue;
                            double c = prev[landing * range + pr] + LADDER_COST + LADDER_PER_BLOCK * Math.abs(delta);
                            if (c < best) {
                                best = c;
                                fromDelta = delta;
                                fromLayer = landing;
                            }
                        }
                    }
                    if (best == Double.POSITIVE_INFINITY) continue;
                    cur[s * range + r] = best + here;
                    int at = (i * layers + s) * range + r;
                    backDelta[at] = (byte) fromDelta;
                    backLayer[at] = (byte) fromLayer;
                }
            }
            double[] swap = prev;
            prev = cur;
            cur = swap;
        }

        int bestR = 0;
        int bestS = 0;
        for (int s = 0; s < layers; s++) {
            for (int r = 0; r < range; r++) {
                if (prev[s * range + r] < prev[bestS * range + bestR]) {
                    bestS = s;
                    bestR = r;
                }
            }
        }
        if (prev[bestS * range + bestR] == Double.POSITIVE_INFINITY) return null;
        int[] walkway = new int[n];
        for (int i = n - 1; i >= 0; i--) {
            walkway[i] = yMin + bestR;
            if (i > 0) {
                int at = (i * layers + bestS) * range + bestR;
                bestR += backDelta[at];
                bestS = backLayer[at];
            }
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

    /**
     * A ladder from route block {@code i - 1} (walkway {@code yPrev}) to {@code i} ({@code y}):
     * the higher block's face is real ground up to its walkway, and neither block is water or
     * spans a drop (the lower one stands within the fill limit of its ground).
     */
    static boolean ladderFits(int[] groundY, int[] waterTop, int i, int yPrev, int y, int limit) {
        if (waterTop[i] != TerrainColumn.NO_WATER || waterTop[i - 1] != TerrainColumn.NO_WATER) return false;
        int upper = y > yPrev ? i : i - 1;
        int lower = y > yPrev ? i - 1 : i;
        return groundY[upper] >= Math.max(y, yPrev) && Math.min(y, yPrev) - groundY[lower] <= limit;
    }

    private static double pinnedCost(int[] groundY, int[] waterTop, int[] pinned, int i, int y, int limit) {
        if (pinned != null && pinned[i] == GROUNDED) {
            if (waterTop[i] == TerrainColumn.NO_WATER && y - groundY[i] > limit) return Double.POSITIVE_INFINITY;
        } else if (pinned != null && pinned[i] != FREE && pinned[i] != y) {
            return Double.POSITIVE_INFINITY;
        }
        return nodeCost(groundY[i], waterTop[i], y, limit);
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
            // Level, or a ladder (a jump of 2+): not part of a staircase.
            if (dir == 0 || Math.abs(walkway[i] - walkway[i - 1]) > 1) {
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
