package com.houseofel.builder.pathfinder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Grid A* over (x, z) for one leg of a route (waypoint to waypoint). Pure: it only reads a
 * {@link TerrainView}, so it runs off the main thread and in unit tests.
 *
 * <p><b>Moves</b>: 8-way, diagonals cost √2. A diagonal is only allowed when both
 * orthogonal neighbours are passable too, so a road can't squeeze between two corners.
 *
 * <p><b>Cost</b> per move: distance + slope penalty + water penalty. The slope penalty
 * grows with the height change and much faster past one block, so the route prefers to
 * wind round a hill rather than climb straight over it. Water costs extra so short
 * crossings win over long ones, but it is never forbidden — the profile bridges it.
 *
 * <p><b>Width</b>: a centre cell is passable only when every column in the square of the
 * road's half-width around it is known and not an obstacle — the whole road must fit.
 *
 * <p><b>Climb</b> ({@link Costs}, from the wizard's {@link PathClimb}):
 * <ul>
 *   <li><i>Gentle</i> charges each move for how steep it is (rise over distance) past a
 *       comfortable grade, growing with the square of the excess, and adds the eight
 *       "knight" moves (two across, one along). A knight move up a slope rises one block
 *       over √5, the gentlest straight line the grid can draw, so on a steep hill the
 *       cheapest way up is a long slanted traverse that folds back at the corridor's edge —
 *       switchbacks — rather than a staircase straight up. A knight move is only allowed
 *       when every cell of its 2×3 box is passable, and the finished path fills in the cell
 *       it skips, so the route stays a chain of touching blocks.</li>
 *   <li><i>Direct</i> makes climbing cheap, and a big straight-on rise (a cliff face)
 *       costs a ladder rather than the quadratic steep penalty.</li>
 * </ul>
 *
 * <p><b>Gaps</b>: with {@link Costs#bridgeGaps()}, heights are first "closed" over a
 * {@link #GAP_RADIUS} window — ravines and dips narrower than about twice that fill in to
 * their rim — so crossing one reads as level ground plus {@link #GAP_COST} a block, and
 * the search no longer winds a long way round it. The height profile then decides the
 * actual deck.
 *
 * <p><b>Bounds</b>: only cells within {@code corridor} blocks of the straight line between
 * the two waypoints are searched, and the search gives up after {@code nodeCap}
 * expansions. On failure it reports the expanded cell that got closest to the goal, which
 * is where the Helper tells the player it got stuck.
 */
public final class GridAStar {

    public static final double SLOPE_COST = 1.5;
    public static final double STEEP_COST = 4.0;
    public static final double WATER_COST = 2.0;
    /** Per block of closed-over ravine: a dry bridge, cheaper than wading round. */
    public static final double GAP_COST = 1.0;
    /** Gentle: grade (rise per block) a road can take without extra charge. */
    public static final double GENTLE_GRADE = 0.4;
    /** Gentle: charge per block of move for the square of the grade past {@link #GENTLE_GRADE}. */
    public static final double GRADE_PENALTY = 24.0;
    /**
     * Gentle: a full about-turn costs this, scaled by (1 − cos θ) / 2 of the turn. Read off
     * the search tree's parent rather than kept as search state, so it's a nudge rather than
     * an exact optimum — plenty to stop a road wiggling up a slope one block at a time.
     */
    public static final double TURN_COST = 6.0;
    /** Direct: a straight-on rise of 2+ (a cliff face), plus {@link #LADDER_PER_BLOCK} per block. */
    public static final double LADDER_COST = 2.0;
    public static final double LADDER_PER_BLOCK = 0.5;
    /** Half-size of the window ravines are closed over: gaps up to about 2 × this + 1 wide. */
    public static final int GAP_RADIUS = 12;
    /** A closed-over dip deeper than this is a gap to bridge (the profile's cut/fill limit). */
    public static final int GAP_DEPTH = 3;

    /**
     * Per-move charges.
     *
     * @param gradePenalty Gentle's steepness charge (0 = off; on also enables knight moves)
     * @param ladder       cliff faces cost this instead of the steep penalty (0 = no ladders)
     * @param bridgeGaps   close ravines over before searching and charge them as gaps
     */
    public record Costs(double slope, double steep, double gradePenalty, double ladder, boolean bridgeGaps) {
        /** Before Phase A (2026-10-09). */
        public static final Costs LEGACY = new Costs(SLOPE_COST, STEEP_COST, 0, 0, false);
        public static final Costs GENTLE = new Costs(SLOPE_COST, STEEP_COST, GRADE_PENALTY, 0, true);
        public static final Costs DIRECT = new Costs(0.5, STEEP_COST, 0, LADDER_COST, true);
    }

    private static final double DIAGONAL = Math.sqrt(2);
    private static final int[] DX = {1, -1, 0, 0, 1, 1, -1, -1, 2, 2, -2, -2, 1, 1, -1, -1};
    private static final int[] DZ = {0, 0, 1, -1, 1, -1, 1, -1, 1, -1, 1, -1, 2, -2, 2, -2};

    public record Point(int x, int z) {}

    /** Either a path (start and goal included) or the place the search got stuck. */
    public record Result(List<Point> path, Point stuckAt, String reason) {
        public boolean found() { return path != null; }

        static Result found(List<Point> path) { return new Result(path, null, null); }

        static Result stuck(Point at, String reason) { return new Result(null, at, reason); }
    }

    private GridAStar() {}

    public static Result find(TerrainView terrain, Point start, Point goal, int halfWidth,
                              int corridor, int nodeCap) {
        return find(terrain, start, goal, halfWidth, corridor, nodeCap, Costs.LEGACY);
    }

    public static Result find(TerrainView terrain, Point start, Point goal, int halfWidth,
                              int corridor, int nodeCap, Costs costs) {
        int margin = corridor + halfWidth + 1;
        int minX = Math.min(start.x(), goal.x()) - margin;
        int minZ = Math.min(start.z(), goal.z()) - margin;
        int w = Math.abs(start.x() - goal.x()) + 2 * margin + 1;
        int h = Math.abs(start.z() - goal.z()) + 2 * margin + 1;
        int cells = w * h;

        int[] surface = new int[cells];
        boolean[] known = new boolean[cells];
        boolean[] water = new boolean[cells];
        // Prefix sums of blocked columns, for the width check in O(1) per cell.
        int[] blockedSum = new int[(w + 1) * (h + 1)];
        for (int iz = 0; iz < h; iz++) {
            int rowSum = 0;
            for (int ix = 0; ix < w; ix++) {
                TerrainColumn column = terrain.column(minX + ix, minZ + iz);
                int idx = iz * w + ix;
                boolean blocked = column == null || column.obstacle();
                if (column != null) {
                    surface[idx] = column.surfaceY();
                    water[idx] = column.isWater();
                    known[idx] = true;
                }
                rowSum += blocked ? 1 : 0;
                blockedSum[(iz + 1) * (w + 1) + ix + 1] = blockedSum[iz * (w + 1) + ix + 1] + rowSum;
            }
        }

        boolean[] passable = new boolean[cells];
        for (int iz = 0; iz < h; iz++) {
            for (int ix = 0; ix < w; ix++) {
                int x = minX + ix;
                int z = minZ + iz;
                if (distanceToSegment(x, z, start, goal) > corridor) continue;
                int x0 = ix - halfWidth, x1 = ix + halfWidth, z0 = iz - halfWidth, z1 = iz + halfWidth;
                if (x0 < 0 || z0 < 0 || x1 >= w || z1 >= h) continue;
                int count = blockedSum[(z1 + 1) * (w + 1) + x1 + 1] - blockedSum[z0 * (w + 1) + x1 + 1]
                        - blockedSum[(z1 + 1) * (w + 1) + x0] + blockedSum[z0 * (w + 1) + x0];
                passable[iz * w + ix] = count == 0;
            }
        }

        int startIdx = (start.z() - minZ) * w + (start.x() - minX);
        int goalIdx = (goal.z() - minZ) * w + (goal.x() - minX);
        if (!passable[startIdx]) return Result.stuck(start, "blocked-start");
        if (!passable[goalIdx]) return Result.stuck(goal, "blocked-goal");

        int[] height = surface;
        boolean[] gap = new boolean[cells];
        if (costs.bridgeGaps()) {
            height = closing(surface, known, w, h, GAP_RADIUS);
            for (int i = 0; i < cells; i++) gap[i] = known[i] && height[i] - surface[i] > GAP_DEPTH;
        }
        boolean knights = costs.gradePenalty() > 0;
        int moves = knights ? 16 : 8;

        float[] g = new float[cells];
        java.util.Arrays.fill(g, Float.POSITIVE_INFINITY);
        int[] parent = new int[cells];
        boolean[] closed = new boolean[cells];
        LongHeap open = new LongHeap();
        g[startIdx] = 0;
        parent[startIdx] = -1;
        open.push(key(heuristic(start.x() - minX, start.z() - minZ, goal, minX, minZ, knights), startIdx));

        int bestIdx = startIdx;
        double bestH = Double.MAX_VALUE;
        int expanded = 0;
        while (!open.isEmpty()) {
            int idx = (int) (open.pop() & 0xffffffffL);
            if (closed[idx]) continue;
            closed[idx] = true;
            if (idx == goalIdx) {
                return Result.found(straighten(reconstruct(parent, goalIdx, w, minX, minZ), passable, w, minX, minZ));
            }
            int ix = idx % w;
            int iz = idx / w;
            double hHere = heuristic(ix, iz, goal, minX, minZ, knights);
            if (hHere < bestH) {
                bestH = hHere;
                bestIdx = idx;
            }
            if (++expanded > nodeCap) {
                return Result.stuck(new Point(minX + bestIdx % w, minZ + bestIdx / w), "node-cap");
            }
            for (int d = 0; d < moves; d++) {
                int nx = ix + DX[d];
                int nz = iz + DZ[d];
                if (nx < 0 || nz < 0 || nx >= w || nz >= h) continue;
                int next = nz * w + nx;
                if (!passable[next] || closed[next]) continue;
                if (d >= 4 && !boxPassable(passable, w, ix, iz, nx, nz)) continue;
                double length = Math.hypot(DX[d], DZ[d]);
                double step = moveCost(costs, length, d >= 4 && d < 8, height[next] - height[idx],
                        water[next], gap[next]);
                if (knights && parent[idx] != -1) {
                    // Gentle: turning costs, by how sharp the turn is from the move that got
                    // here, so the road holds a traverse instead of wiggling straight up.
                    int px = ix - parent[idx] % w;
                    int pz = iz - parent[idx] / w;
                    double cos = (px * DX[d] + pz * DZ[d]) / (Math.hypot(px, pz) * length);
                    step += TURN_COST * (1 - cos) / 2;
                }
                float tentative = (float) (g[idx] + step);
                if (tentative < g[next]) {
                    g[next] = tentative;
                    parent[next] = idx;
                    open.push(key(tentative + heuristic(nx, nz, goal, minX, minZ, knights), next));
                }
            }
        }
        return Result.stuck(new Point(minX + bestIdx % w, minZ + bestIdx / w), "no-route");
    }

    /** Every cell of the box a diagonal or knight move spans must be passable. */
    private static boolean boxPassable(boolean[] passable, int w, int ix, int iz, int nx, int nz) {
        for (int z = Math.min(iz, nz); z <= Math.max(iz, nz); z++) {
            for (int x = Math.min(ix, nx); x <= Math.max(ix, nx); x++) {
                if (!passable[z * w + x]) return false;
            }
        }
        return true;
    }

    /** Distance plus slope and water penalties for one move. */
    static double moveCost(boolean diagonal, int fromY, int toY, boolean intoWater) {
        return moveCost(Costs.LEGACY, diagonal ? DIAGONAL : 1.0, diagonal, toY - fromY, intoWater, false);
    }

    /**
     * @param length   the move's length (1, √2, or √5 for a knight move)
     * @param diagonal a one-block diagonal step (a ladder can't hang on one)
     */
    static double moveCost(Costs costs, double length, boolean diagonal, int dy, boolean intoWater, boolean intoGap) {
        int rise = Math.abs(dy);
        double cost = length + costs.slope() * rise;
        if (rise > 1) {
            // Direct climbs a cliff face head-on with a ladder; only a straight step can hang one.
            if (costs.ladder() > 0 && length == 1.0) cost += costs.ladder() + LADDER_PER_BLOCK * rise;
            else cost += costs.steep() * (rise - 1) * (rise - 1);
        }
        if (costs.gradePenalty() > 0) {
            double excess = Math.max(0, rise / length - GENTLE_GRADE);
            cost += costs.gradePenalty() * length * excess * excess;
        }
        if (intoWater) cost += WATER_COST * length;
        else if (intoGap) cost += GAP_COST * length;
        return cost;
    }

    /**
     * Morphological closing (max then min over a square window) of the known heights: fills
     * dips narrower than the window up to their rims, leaves slopes, hills and cliff edges
     * alone, and never lowers anything. Unknown columns don't take part.
     */
    static int[] closing(int[] heights, boolean[] known, int w, int h, int radius) {
        int[] grown = slide(heights, known, w, h, radius, true);
        int[] closed = slide(grown, known, w, h, radius, false);
        for (int i = 0; i < closed.length; i++) {
            closed[i] = known[i] ? Math.max(closed[i], heights[i]) : heights[i];
        }
        return closed;
    }

    /** Separable max (or min) over a (2r+1)² square, skipping unknown columns. */
    private static int[] slide(int[] in, boolean[] known, int w, int h, int r, boolean max) {
        int none = max ? Integer.MIN_VALUE : Integer.MAX_VALUE;
        int[] rows = new int[in.length];
        for (int z = 0; z < h; z++) {
            for (int x = 0; x < w; x++) {
                int best = none;
                for (int k = Math.max(0, x - r); k <= Math.min(w - 1, x + r); k++) {
                    int i = z * w + k;
                    if (known[i]) best = max ? Math.max(best, in[i]) : Math.min(best, in[i]);
                }
                rows[z * w + x] = best;
            }
        }
        int[] out = new int[in.length];
        for (int z = 0; z < h; z++) {
            for (int x = 0; x < w; x++) {
                int best = none;
                for (int k = Math.max(0, z - r); k <= Math.min(h - 1, z + r); k++) {
                    int v = rows[k * w + x];
                    if (v != none) best = max ? Math.max(best, v) : Math.min(best, v);
                }
                out[z * w + x] = best == none ? in[z * w + x] : best;
            }
        }
        return out;
    }

    /**
     * Octile distance — admissible on the 8-way grid since no move costs less than its
     * length. With knight moves, straight-line distance (a knight move is shorter than its
     * octile distance). Tiny tie-break toward the goal.
     */
    private static double heuristic(int ix, int iz, Point goal, int minX, int minZ, boolean knights) {
        int dx = Math.abs(minX + ix - goal.x());
        int dz = Math.abs(minZ + iz - goal.z());
        double estimate = knights ? Math.hypot(dx, dz) : Math.max(dx, dz) + (DIAGONAL - 1) * Math.min(dx, dz);
        return estimate * 1.0001;
    }

    static double distanceToSegment(int x, int z, Point a, Point b) {
        double vx = b.x() - a.x();
        double vz = b.z() - a.z();
        double len2 = vx * vx + vz * vz;
        double t = len2 == 0 ? 0 : Math.clamp(((x - a.x()) * vx + (z - a.z()) * vz) / len2, 0, 1);
        double px = a.x() + t * vx - x;
        double pz = a.z() + t * vz - z;
        return Math.sqrt(px * px + pz * pz);
    }

    /** The cells from start to goal; a knight move gets its skipped cell (one diagonal step in) filled in. */
    private static List<Point> reconstruct(int[] parent, int goalIdx, int w, int minX, int minZ) {
        List<Point> path = new ArrayList<>();
        for (int idx = goalIdx; idx != -1; idx = parent[idx]) {
            Point here = new Point(minX + idx % w, minZ + idx / w);
            if (!path.isEmpty()) {
                Point after = path.getLast();
                int dx = after.x() - here.x();
                int dz = after.z() - here.z();
                if (Math.abs(dx) + Math.abs(dz) == 3) {
                    path.add(new Point(here.x() + Integer.signum(dx), here.z() + Integer.signum(dz)));
                }
            }
            path.add(here);
        }
        Collections.reverse(path);
        return path;
    }

    /** How far ahead {@link #straighten} looks for the path coming back beside itself. */
    static final int STRAIGHTEN_LOOKAHEAD = 12;

    /**
     * Cuts out wiggles: where the path comes back to a cell touching one it passed a few
     * steps earlier, step straight there (if the move's box is passable). A wiggle packs
     * route blocks close together, and the walkway climbs a block per route block — so two
     * of them side by side could stand two or more blocks apart (Kyle, 2026-10-09: a Direct
     * road up a steep peak came out unwalkable).
     */
    static List<Point> straighten(List<Point> path, boolean[] passable, int w, int minX, int minZ) {
        List<Point> out = new ArrayList<>(path.size());
        int i = 0;
        while (i < path.size()) {
            Point here = path.get(i);
            out.add(here);
            int next = i + 1;
            for (int j = Math.min(path.size() - 1, i + STRAIGHTEN_LOOKAHEAD); j > i + 1; j--) {
                Point there = path.get(j);
                if (Math.max(Math.abs(there.x() - here.x()), Math.abs(there.z() - here.z())) > 1) continue;
                if (!boxPassable(passable, w, here.x() - minX, here.z() - minZ, there.x() - minX, there.z() - minZ)) continue;
                next = j;
                break;
            }
            i = next;
        }
        return out;
    }

    /** Non-negative float bits sort the same as the floats, so (f, index) packs into one long. */
    private static long key(double f, int idx) {
        return ((long) Float.floatToIntBits((float) f) << 32) | (idx & 0xffffffffL);
    }

    /** Minimal binary min-heap of longs — avoids boxing a few hundred thousand entries. */
    private static final class LongHeap {
        private long[] items = new long[1024];
        private int size;

        boolean isEmpty() { return size == 0; }

        void push(long value) {
            if (size == items.length) items = java.util.Arrays.copyOf(items, size * 2);
            int i = size++;
            while (i > 0) {
                int p = (i - 1) >>> 1;
                if (items[p] <= value) break;
                items[i] = items[p];
                i = p;
            }
            items[i] = value;
        }

        long pop() {
            long top = items[0];
            long last = items[--size];
            int i = 0;
            while (true) {
                int c = 2 * i + 1;
                if (c >= size) break;
                if (c + 1 < size && items[c + 1] < items[c]) c++;
                if (items[c] >= last) break;
                items[i] = items[c];
                i = c;
            }
            items[i] = last;
            return top;
        }
    }
}
