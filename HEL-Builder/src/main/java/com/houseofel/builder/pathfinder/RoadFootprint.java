package com.houseofel.builder.pathfinder;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Every (x, z) column the road covers, worked out once from the planned centre line and
 * the width. Pure and deterministic, so a resumed job rebuilds exactly the same list and
 * a cursor into it means the same column after a restart.
 *
 * <p><b>Diagonals.</b> A column belongs to the road when its centre is within half the
 * width (plus half a block) of the centre <em>line</em> — the segments between route
 * blocks, not just the blocks themselves. Sweeping a disc along the line like this keeps a
 * diagonal stretch the full width with no holes, where a perpendicular offset from each
 * centre block would leave a checkerboard. Each column then takes the height and kind of
 * the route block nearest to it, so the walkway steps the way the centre line does.
 *
 * <p><b>Heights.</b> Taking each column's height from its nearest route block left a
 * 5-wide Direct road up a peak with edge columns two blocks apart (Kyle, 2026-10-09): on a
 * climbing diagonal or bend, two columns side by side can be nearest to route blocks two
 * steps apart. So with {@code smooth} on, the route blocks' own columns, a lookout
 * platform, and every column of the two blocks either side of a ladder keep their block's
 * height (fixed), and every other column takes the middle of the range that stays within
 * one block of each fixed column per step away — L = max(F − distance), U = min(F +
 * distance), height = ⌊(L + U) / 2⌋. Both bounds change by at most one per step, so two
 * side-by-side columns never differ by more than one block wherever the fixed columns can
 * be joined that gently. Steps aren't counted across a ladder. Where they can't (two legs
 * of a tight hairpin at different heights side by side, the cliff beside a ladder), L &gt;
 * U and the column keeps its nearest block's height — a real drop there. Off for the
 * raised boardwalk and saves from before this change.
 *
 * <p><b>Lookouts.</b> A road that ends (or starts) on a bridge block — an air point, or out
 * over water — finishes in a square platform one block wider than the road each side,
 * and isn't cut square there (so its rails close it in).
 *
 * <p>Cells are ordered route block by route block, start to end.
 */
public final class RoadFootprint {

    /**
     * One column of road.
     *
     * @param node  index of the nearest route block — height and kind come from it
     * @param edge  an outermost column (a 4-neighbour is off the road), on roads 3+ wide
     * @param left  which side of the centre line this column is on, looking along the route
     * @param along distance along the route at its route block, for accent spacing
     * @param walkwayY this column's walkway (see Heights above)
     */
    public record Cell(int x, int z, int node, boolean edge, boolean left, double along, int walkwayY) {}

    private final List<Cell> cells;
    private final Map<Long, Cell> byColumn;

    private RoadFootprint(List<Cell> cells) {
        this.cells = List.copyOf(cells);
        this.byColumn = new HashMap<>();
        for (Cell cell : this.cells) byColumn.put(key(cell.x(), cell.z()), cell);
    }

    public List<Cell> cells() { return cells; }

    /** The road column at (x, z), or null when it's off the road. */
    public Cell at(int x, int z) { return byColumn.get(key(x, z)); }

    public static long key(int x, int z) {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }

    public static RoadFootprint of(List<RoutePlan.Node> nodes, int width) {
        return of(nodes, width, true);
    }

    public static RoadFootprint of(List<RoutePlan.Node> nodes, int width, boolean smooth) {
        int n = nodes.size();
        double reach = PathWidths.halfWidth(width) + 0.5;
        int box = PathWidths.halfWidth(width) + 1;
        double[] along = alongDistances(nodes);

        // Nearest route block for every column within reach of the line.
        Map<Long, Integer> nearest = new HashMap<>();
        Map<Long, Double> nearestDist = new HashMap<>();
        for (int i = 0; i < n; i++) {
            RoutePlan.Node node = nodes.get(i);
            for (int dx = -box; dx <= box; dx++) {
                for (int dz = -box; dz <= box; dz++) {
                    int x = node.x() + dx;
                    int z = node.z() + dz;
                    if (distanceToLine(nodes, i, x, z) > reach) continue;
                    if (beyondEnd(nodes, x, z, reach)) continue;
                    double toNode = Math.hypot(dx, dz);
                    long k = key(x, z);
                    Double best = nearestDist.get(k);
                    if (best == null || toNode < best - 1e-9) {
                        nearestDist.put(k, toNode);
                        nearest.put(k, i);
                    }
                }
            }
        }

        // A diagonal step whose two route blocks only touch at a corner can't be walked (Kyle,
        // 2026-10-09: 1-wide diagonal roads came out as corner-to-corner blocks in a trench).
        // Wide roads already cover the corner; for the rest, fill it in, taking the earlier
        // route block's height so a climb meets it as a landing and then a step up.
        for (int i = 0; i + 1 < n; i++) {
            RoutePlan.Node a = nodes.get(i);
            RoutePlan.Node b = nodes.get(i + 1);
            if (a.x() == b.x() || a.z() == b.z()) continue;
            if (nearest.containsKey(key(b.x(), a.z())) || nearest.containsKey(key(a.x(), b.z()))) continue;
            nearest.put(key(b.x(), a.z()), i);
        }

        // A lookout platform at a bridge-block end: the square around it, one wider each side.
        int platform = PathWidths.halfWidth(width) + 1;
        for (int end : new int[]{0, n - 1}) {
            if (n == 0 || !isPlatformEnd(nodes, end)) continue;
            RoutePlan.Node e = nodes.get(end);
            for (int dx = -platform; dx <= platform; dx++) {
                for (int dz = -platform; dz <= platform; dz++) nearest.putIfAbsent(key(e.x() + dx, e.z() + dz), end);
            }
        }

        Map<Long, Integer> heights = smooth ? smoothHeights(nodes, nearest) : Map.of();

        List<Cell> cells = new ArrayList<>(nearest.size());
        boolean edges = width >= 3;
        for (Map.Entry<Long, Integer> entry : nearest.entrySet()) {
            int x = (int) (entry.getKey() >> 32);
            int z = (int) (long) entry.getKey();
            int i = entry.getValue();
            int[] dir = direction(nodes, i);
            boolean edge = edges && (sideOpen(nearest, x, z, 1, 0, dir) || sideOpen(nearest, x, z, -1, 0, dir)
                    || sideOpen(nearest, x, z, 0, 1, dir) || sideOpen(nearest, x, z, 0, -1, dir));
            RoutePlan.Node node = nodes.get(i);
            long cross = (long) dir[0] * (z - node.z()) - (long) dir[1] * (x - node.x());
            cells.add(new Cell(x, z, i, edge, cross < 0, along[i], heights.getOrDefault(entry.getKey(), node.walkwayY())));
        }
        cells.sort(Comparator.comparingInt(Cell::node)
                .thenComparingInt(c -> Math.abs(c.x() - nodes.get(c.node()).x()) + Math.abs(c.z() - nodes.get(c.node()).z()))
                .thenComparingInt(Cell::x).thenComparingInt(Cell::z));
        return new RoadFootprint(cells);
    }

    /**
     * True when the neighbour at (dx, dz) is off the road <em>and</em> lies to the side of
     * the direction of travel — so kerbs run down the sides, not across the road's ends.
     */
    private static boolean sideOpen(Map<Long, Integer> road, int x, int z, int dx, int dz, int[] dir) {
        if (road.containsKey(key(x + dx, z + dz))) return false;
        long dot = Math.abs((long) dx * dir[0] + (long) dz * dir[1]);
        long cross = Math.abs((long) dx * dir[1] - (long) dz * dir[0]);
        return cross >= dot;
    }

    /** Distance along the route at each route block; diagonal steps count √2. */
    public static double[] alongDistances(List<RoutePlan.Node> nodes) {
        double[] along = new double[nodes.size()];
        for (int i = 1; i < nodes.size(); i++) {
            RoutePlan.Node a = nodes.get(i - 1);
            RoutePlan.Node b = nodes.get(i);
            along[i] = along[i - 1] + Math.hypot(b.x() - a.x(), b.z() - a.z());
        }
        return along;
    }

    /**
     * Local direction of travel at a route block, from a few blocks either side so a
     * zig-zag of single diagonal steps reads as one steady heading.
     */
    public static int[] direction(List<RoutePlan.Node> nodes, int i) {
        int from = Math.max(0, i - 2);
        int to = Math.min(nodes.size() - 1, i + 2);
        int dx = nodes.get(to).x() - nodes.get(from).x();
        int dz = nodes.get(to).z() - nodes.get(from).z();
        if (dx == 0 && dz == 0) return new int[]{1, 0};
        return new int[]{dx, dz};
    }

    /** A road end on a bridge block gets a lookout platform. */
    public static boolean isPlatformEnd(List<RoutePlan.Node> nodes, int i) {
        return nodes.size() >= 2 && (i == 0 || i == nodes.size() - 1)
                && nodes.get(i).kind() == HeightProfile.Kind.BRIDGE;
    }

    /** Column heights per the Heights rule in the class comment. */
    static Map<Long, Integer> smoothHeights(List<RoutePlan.Node> nodes, Map<Long, Integer> nearest) {
        Map<Long, Integer> fixed = new HashMap<>();
        for (Map.Entry<Long, Integer> e : nearest.entrySet()) {
            int i = e.getValue();
            RoutePlan.Node node = nodes.get(i);
            int x = (int) (e.getKey() >> 32);
            int z = (int) (long) e.getKey();
            boolean centre = x == node.x() && z == node.z();
            // Bridge decks step column by column too (Kyle, 2026-10-09: a diagonal bridge on a
            // hillside left deck blocks two apart); a lookout platform stays flat.
            if (centre || isPlatformEnd(nodes, i) || besideLadder(nodes, i)) fixed.put(e.getKey(), node.walkwayY());
        }
        for (int i = 0; i < nodes.size(); i++) {
            RoutePlan.Node node = nodes.get(i);
            long k = key(node.x(), node.z());
            if (nearest.containsKey(k)) fixed.put(k, node.walkwayY());
        }
        Map<Long, Integer> lower = spread(nodes, nearest, fixed, true);
        Map<Long, Integer> upper = spread(nodes, nearest, fixed, false);
        Map<Long, Integer> heights = new HashMap<>();
        for (Map.Entry<Long, Integer> e : nearest.entrySet()) {
            Integer l = lower.get(e.getKey());
            Integer u = upper.get(e.getKey());
            Integer f = fixed.get(e.getKey());
            int own = nodes.get(e.getValue()).walkwayY();
            if (f != null) {
                heights.put(e.getKey(), f);
                continue;
            }
            heights.put(e.getKey(), l == null || u == null || l > u ? own : Math.floorDiv(l + u, 2));
        }
        clipColumns(nodes, nearest, fixed, heights);
        return heights;
    }

    /**
     * Spikes and ridges (Kyle, 2026-10-11: "spiky", and a raised strip down the middle that
     * looked like it went somewhere else): a column higher than both its neighbours along one
     * line — along the road or across it — comes down to the higher of the two, and one lower
     * than both comes up to the lower, but only if that leaves it within a block of all four
     * neighbours, so it can only smooth. Route blocks' own columns count too; the blocks
     * beside a ladder and a lookout platform keep their height.
     */
    private static void clipColumns(List<RoutePlan.Node> nodes, Map<Long, Integer> nearest, Map<Long, Integer> fixed,
                                    Map<Long, Integer> heights) {
        int[][] axes = {{1, 0}, {0, 1}};
        for (int round = 0; round < 8; round++) {
            boolean changed = false;
            for (Map.Entry<Long, Integer> e : nearest.entrySet()) {
                long k = e.getKey();
                int i = e.getValue();
                if (besideLadder(nodes, i) || isPlatformEnd(nodes, i)) continue;
                int x = (int) (k >> 32);
                int z = (int) (long) k;
                int h = heights.get(k);
                Integer[] around = new Integer[4];
                int[][] sides = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
                for (int s = 0; s < 4; s++) {
                    long nk = key(x + sides[s][0], z + sides[s][1]);
                    Integer to = nearest.get(nk);
                    if (to == null) continue;
                    if (Math.abs(to - i) == 1 && RoutePlan.ladderBefore(nodes, Math.max(to, i))) continue;
                    around[s] = heights.get(nk);
                }
                int want = h;
                for (int a = 0; a < 2 && want == h; a++) {
                    Integer p = around[2 * a];
                    Integer q = around[2 * a + 1];
                    if (p == null || q == null) continue;
                    if (p < h && q < h) want = Math.max(p, q);
                    else if (p > h && q > h) want = Math.min(p, q);
                }
                if (want == h) continue;
                boolean gentle = true;
                for (Integer n : around) if (n != null && Math.abs(n - want) > 1) gentle = false;
                if (!gentle) continue;
                heights.put(k, want);
                changed = true;
            }
            if (!changed) return;
        }
    }

    private static boolean besideLadder(List<RoutePlan.Node> nodes, int i) {
        return RoutePlan.ladderBefore(nodes, i) || RoutePlan.ladderBefore(nodes, i + 1);
    }

    /**
     * Lower bound (max of F − steps) or upper bound (min of F + steps) over the road's
     * columns from the fixed ones, stepping side to side; never across a ladder.
     */
    private static Map<Long, Integer> spread(List<RoutePlan.Node> nodes, Map<Long, Integer> nearest,
                                             Map<Long, Integer> fixed, boolean lower) {
        Map<Long, Integer> bound = new HashMap<>(fixed);
        java.util.PriorityQueue<long[]> queue = new java.util.PriorityQueue<>(
                (a, b) -> lower ? Long.compare(b[1], a[1]) : Long.compare(a[1], b[1]));
        for (Map.Entry<Long, Integer> e : fixed.entrySet()) queue.add(new long[]{e.getKey(), e.getValue()});
        int[][] sides = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!queue.isEmpty()) {
            long[] top = queue.poll();
            long k = top[0];
            if (bound.get(k) != top[1]) continue;
            int x = (int) (k >> 32);
            int z = (int) (long) k;
            int from = nearest.get(k);
            for (int[] d : sides) {
                long nk = key(x + d[0], z + d[1]);
                Integer to = nearest.get(nk);
                if (to == null || fixed.containsKey(nk)) continue;
                if (Math.abs(to - from) == 1 && RoutePlan.ladderBefore(nodes, Math.max(to, from))) continue;
                int value = (int) top[1] + (lower ? -1 : 1);
                Integer have = bound.get(nk);
                if (have == null || (lower ? value > have : value < have)) {
                    bound.put(nk, value);
                    queue.add(new long[]{nk, value});
                }
            }
        }
        return bound;
    }

    /**
     * Square ends: the road stops level with its start and end blocks instead of bulging
     * half a width past them, so a 7-wide road marked to a doorstep doesn't run 3 past it.
     * Not at a lookout end, which is closed in by its platform and rails.
     */
    static boolean beyondEnd(List<RoutePlan.Node> nodes, int x, int z, double reach) {
        if (nodes.size() < 2) return false;
        RoutePlan.Node start = nodes.get(0);
        RoutePlan.Node second = nodes.get(1);
        if (!isPlatformEnd(nodes, 0) && Math.hypot(x - start.x(), z - start.z()) <= reach + 1
                && (long) (x - start.x()) * (second.x() - start.x()) + (long) (z - start.z()) * (second.z() - start.z()) < 0) {
            return true;
        }
        RoutePlan.Node end = nodes.getLast();
        RoutePlan.Node before = nodes.get(nodes.size() - 2);
        return !isPlatformEnd(nodes, nodes.size() - 1) && Math.hypot(x - end.x(), z - end.z()) <= reach + 1
                && (long) (x - end.x()) * (end.x() - before.x()) + (long) (z - end.z()) * (end.z() - before.z()) > 0;
    }

    /** Distance from a column centre to the centre line segments touching route block {@code i}. */
    private static double distanceToLine(List<RoutePlan.Node> nodes, int i, int x, int z) {
        RoutePlan.Node here = nodes.get(i);
        double best = Math.hypot(x - here.x(), z - here.z());
        if (i > 0) best = Math.min(best, segment(nodes.get(i - 1), here, x, z));
        if (i + 1 < nodes.size()) best = Math.min(best, segment(here, nodes.get(i + 1), x, z));
        return best;
    }

    private static double segment(RoutePlan.Node a, RoutePlan.Node b, int x, int z) {
        double vx = b.x() - a.x();
        double vz = b.z() - a.z();
        double len2 = vx * vx + vz * vz;
        double t = len2 == 0 ? 0 : Math.clamp(((x - a.x()) * vx + (z - a.z()) * vz) / len2, 0, 1);
        return Math.hypot(a.x() + t * vx - x, a.z() + t * vz - z);
    }
}
