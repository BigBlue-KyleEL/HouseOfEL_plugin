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
    /** A height change on a sharp curve (see {@code curve}): a staircase lands before it turns. */
    static final double TURN_CHANGE_COST = 2.5;
    /** Longest one-block bump or dip that {@link #clip} flattens. */
    static final int CLIP_RUN = 6;
    static final double LADDER_PER_BLOCK = 0.5;
    /**
     * Extra for a ladder that needs a built wall (no ground behind it, or its foot on a deck
     * over a drop): only worth it when nothing else reaches the height — an air point above
     * the last one — never to save a bridge a little height.
     */
    static final double BUILT_LADDER_COST = 40.0;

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
        return solve(groundY, waterTop, rules, sideBySide, pinned, null);
    }

    /**
     * @param curve per route block: on a sharp curve, where the walkway should stay level
     *                (Kyle, 2026-10-11: climbing round a tight curve split the road — the
     *                inside of the bend took its height from further up the climb); null = none
     */
    public static Result solve(int[] groundY, int[] waterTop, Rules rules, boolean[] sideBySide, int[] pinned,
                               boolean[] curve) {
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
                            double change = curve != null && (curve[i] || curve[i - 1]) ? TURN_CHANGE_COST : CHANGE_COST;
                            double c = prev[ps * range + pr] + (delta == 0 ? 0 : change);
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
                            // On a curve a ladder pays the curve's charge per block too, so it never
                            // beats stairs just because stairs on a bend are discouraged.
                            double bend = curve != null && (curve[i] || curve[i - 1]) ? TURN_CHANGE_COST * Math.abs(delta) : 0;
                            double built = onGround(groundY, i, yMin + pr, yMin + r, limit) ? 0 : BUILT_LADDER_COST;
                            double c = prev[landing * range + pr] + LADDER_COST + LADDER_PER_BLOCK * Math.abs(delta) + bend + built;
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

        clip(walkway, groundY, waterTop, pinned, limit);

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
        // Not in water. Anywhere else the job backs the ladder: real ground where there is
        // some, otherwise a wall it builds in the style's material — so Direct can climb to a
        // point in mid-air too (Kyle, 2026-10-11: "Direct should be able to, because of ladders").
        return waterTop[i] == TerrainColumn.NO_WATER && waterTop[i - 1] == TerrainColumn.NO_WATER;
    }

    /** A ladder with real ground behind it and its foot on the ground (no wall to build). */
    static boolean onGround(int[] groundY, int i, int yPrev, int y, int limit) {
        int upper = y > yPrev ? i : i - 1;
        int lower = y > yPrev ? i - 1 : i;
        return groundY[upper] >= Math.max(y, yPrev) && Math.min(y, yPrev) - groundY[lower] <= limit;
    }

    /**
     * The most the walkway can climb (or drop) over {@code steps} route blocks: one a block,
     * or with ladders (Direct) a ladder of up to {@link Rules#ladderMax()} then the landing
     * between flights. A quick check for a point being marked; the planner has the final say.
     */
    public static int maxClimb(int steps, Rules rules) {
        if (steps <= 0) return 0;
        if (rules.ladderMax() <= 1) return steps;
        int ladders = (steps + rules.landing()) / (rules.landing() + 1);
        return ladders * rules.ladderMax() + (steps - ladders);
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

    /**
     * Flattens short spikes (Kyle, 2026-10-11: "it's spiky — these could have been flat"): a
     * run of up to {@link #CLIP_RUN} route blocks one above (or below) both its neighbours
     * drops (or rises) to their level, where the ground there allows it — within the cut/fill
     * limit, or still a bridge where it was one, never into water, never at a pinned (air)
     * point. Repeats until nothing changes, so a two-step bump comes down one step at a time.
     */
    static void clip(int[] walkway, int[] groundY, int[] waterTop, int[] pinned, int limit) {
        int n = walkway.length;
        for (int guard = 0; guard < 64; guard++) {
            boolean changed = false;
            int i = 1;
            while (i < n - 1) {
                int v = walkway[i];
                int j = i;
                while (j + 1 < n && walkway[j + 1] == v) j++;
                if (j + 1 < n) {
                    int a = walkway[i - 1];
                    if (a == walkway[j + 1] && Math.abs(a - v) == 1 && j - i + 1 <= CLIP_RUN
                            && canTake(i, j, a, v, groundY, waterTop, pinned, limit)) {
                        for (int k = i; k <= j; k++) walkway[k] = a;
                        changed = true;
                    }
                }
                i = j + 1;
            }
            if (!changed) return;
        }
    }

    private static boolean canTake(int from, int to, int y, int was, int[] groundY, int[] waterTop, int[] pinned,
                                   int limit) {
        for (int k = from; k <= to; k++) {
            if (pinned != null && pinned[k] != FREE && pinned[k] != GROUNDED) return false;
            if (waterTop[k] != TerrainColumn.NO_WATER) {
                if (y < waterTop[k] + 1) return false;
                continue;
            }
            int d = y - groundY[k];
            boolean bridgeBefore = was - groundY[k] > limit;
            if (bridgeBefore ? d <= limit && d < -limit : Math.abs(d) > limit) return false;
            if (pinned != null && pinned[k] == GROUNDED && d > limit) return false;
        }
        return true;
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
