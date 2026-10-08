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
 * <p><b>Bounds</b>: only cells within {@code corridor} blocks of the straight line between
 * the two waypoints are searched, and the search gives up after {@code nodeCap}
 * expansions. On failure it reports the expanded cell that got closest to the goal, which
 * is where the Helper tells the player it got stuck.
 */
public final class GridAStar {

    public static final double SLOPE_COST = 1.5;
    public static final double STEEP_COST = 4.0;
    public static final double WATER_COST = 2.0;

    private static final double DIAGONAL = Math.sqrt(2);
    private static final int[] DX = {1, -1, 0, 0, 1, 1, -1, -1};
    private static final int[] DZ = {0, 0, 1, -1, 1, -1, 1, -1};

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
        int margin = corridor + halfWidth + 1;
        int minX = Math.min(start.x(), goal.x()) - margin;
        int minZ = Math.min(start.z(), goal.z()) - margin;
        int w = Math.abs(start.x() - goal.x()) + 2 * margin + 1;
        int h = Math.abs(start.z() - goal.z()) + 2 * margin + 1;
        int cells = w * h;

        int[] surface = new int[cells];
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

        float[] g = new float[cells];
        java.util.Arrays.fill(g, Float.POSITIVE_INFINITY);
        int[] parent = new int[cells];
        boolean[] closed = new boolean[cells];
        LongHeap open = new LongHeap();
        g[startIdx] = 0;
        parent[startIdx] = -1;
        open.push(key(heuristic(start.x() - minX, start.z() - minZ, goal, minX, minZ), startIdx));

        int bestIdx = startIdx;
        double bestH = Double.MAX_VALUE;
        int expanded = 0;
        while (!open.isEmpty()) {
            int idx = (int) (open.pop() & 0xffffffffL);
            if (closed[idx]) continue;
            closed[idx] = true;
            if (idx == goalIdx) return Result.found(reconstruct(parent, goalIdx, w, minX, minZ));
            int ix = idx % w;
            int iz = idx / w;
            double hHere = heuristic(ix, iz, goal, minX, minZ);
            if (hHere < bestH) {
                bestH = hHere;
                bestIdx = idx;
            }
            if (++expanded > nodeCap) {
                return Result.stuck(new Point(minX + bestIdx % w, minZ + bestIdx / w), "node-cap");
            }
            for (int d = 0; d < 8; d++) {
                int nx = ix + DX[d];
                int nz = iz + DZ[d];
                if (nx < 0 || nz < 0 || nx >= w || nz >= h) continue;
                int next = nz * w + nx;
                if (!passable[next] || closed[next]) continue;
                boolean diagonal = d >= 4;
                if (diagonal && (!passable[iz * w + nx] || !passable[nz * w + ix])) continue;
                double step = moveCost(diagonal, surface[idx], surface[next], water[next]);
                float tentative = (float) (g[idx] + step);
                if (tentative < g[next]) {
                    g[next] = tentative;
                    parent[next] = idx;
                    open.push(key(tentative + heuristic(nx, nz, goal, minX, minZ), next));
                }
            }
        }
        return Result.stuck(new Point(minX + bestIdx % w, minZ + bestIdx / w), "no-route");
    }

    /** Distance plus slope and water penalties for one move. */
    static double moveCost(boolean diagonal, int fromY, int toY, boolean intoWater) {
        double base = diagonal ? DIAGONAL : 1.0;
        int rise = Math.abs(toY - fromY);
        int steep = Math.max(0, rise - 1);
        return base + SLOPE_COST * rise + STEEP_COST * steep * steep + (intoWater ? WATER_COST * base : 0);
    }

    /** Octile distance — admissible since no move costs less than its length. Tiny tie-break toward the goal. */
    private static double heuristic(int ix, int iz, Point goal, int minX, int minZ) {
        int dx = Math.abs(minX + ix - goal.x());
        int dz = Math.abs(minZ + iz - goal.z());
        double octile = Math.max(dx, dz) + (DIAGONAL - 1) * Math.min(dx, dz);
        return octile * 1.0001;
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

    private static List<Point> reconstruct(int[] parent, int goalIdx, int w, int minX, int minZ) {
        List<Point> path = new ArrayList<>();
        for (int idx = goalIdx; idx != -1; idx = parent[idx]) {
            path.add(new Point(minX + idx % w, minZ + idx / w));
        }
        Collections.reverse(path);
        return path;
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
