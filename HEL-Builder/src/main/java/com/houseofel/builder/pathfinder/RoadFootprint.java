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
 * <p>Cells are ordered route block by route block, start to end, which is the order the
 * Helper works them in every pass.
 */
public final class RoadFootprint {

    /**
     * One column of road.
     *
     * @param node  index of the nearest route block — height and kind come from it
     * @param edge  an outermost column (a 4-neighbour is off the road), on roads 3+ wide
     * @param left  which side of the centre line this column is on, looking along the route
     * @param along distance along the route at its route block, for accent spacing
     */
    public record Cell(int x, int z, int node, boolean edge, boolean left, double along) {}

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
            cells.add(new Cell(x, z, i, edge, cross < 0, along[i]));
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

    /**
     * Square ends: the road stops level with its start and end blocks instead of bulging
     * half a width past them, so a 7-wide road marked to a doorstep doesn't run 3 past it.
     */
    static boolean beyondEnd(List<RoutePlan.Node> nodes, int x, int z, double reach) {
        if (nodes.size() < 2) return false;
        RoutePlan.Node start = nodes.get(0);
        RoutePlan.Node second = nodes.get(1);
        if (Math.hypot(x - start.x(), z - start.z()) <= reach + 1
                && (long) (x - start.x()) * (second.x() - start.x()) + (long) (z - start.z()) * (second.z() - start.z()) < 0) {
            return true;
        }
        RoutePlan.Node end = nodes.getLast();
        RoutePlan.Node before = nodes.get(nodes.size() - 2);
        return Math.hypot(x - end.x(), z - end.z()) <= reach + 1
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
