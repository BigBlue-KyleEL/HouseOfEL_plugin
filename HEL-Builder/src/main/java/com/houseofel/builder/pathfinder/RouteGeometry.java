package com.houseofel.builder.pathfinder;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Pure geometry shared by marking, sampling and the preview. */
public final class RouteGeometry {

    /** Half a chunk's diagonal, rounded up: a chunk is in range if its centre is within this of it. */
    private static final double CHUNK_REACH = 12;

    private RouteGeometry() {}

    public static double distance(GridAStar.Point a, GridAStar.Point b) {
        return Math.hypot(a.x() - b.x(), a.z() - b.z());
    }

    /** The route-length limit is checked on this: straight lines between consecutive points. */
    public static double straightLength(List<GridAStar.Point> points) {
        double total = 0;
        for (int i = 1; i < points.size(); i++) total += distance(points.get(i - 1), points.get(i));
        return total;
    }

    public static long chunkKey(int chunkX, int chunkZ) {
        return ((long) chunkX << 32) ^ (chunkZ & 0xffffffffL);
    }

    public static int chunkX(long key) {
        return (int) (key >> 32);
    }

    public static int chunkZ(long key) {
        return (int) key;
    }

    /**
     * Every chunk that the planner may read for these waypoints: anything within each leg's
     * search corridor plus the road's half-width (the width check looks that far sideways).
     * Ordered leg by leg from the start, so sampling fills in roughly along the route.
     */
    public static Set<Long> corridorChunks(List<GridAStar.Point> waypoints, int width) {
        int halfWidth = PathWidths.halfWidth(width);
        Set<Long> chunks = new LinkedHashSet<>();
        for (int leg = 0; leg + 1 < waypoints.size(); leg++) {
            GridAStar.Point a = waypoints.get(leg);
            GridAStar.Point b = waypoints.get(leg + 1);
            int reach = RoutePlanner.corridorFor(distance(a, b)) + halfWidth + 1;
            int minCx = (Math.min(a.x(), b.x()) - reach) >> 4;
            int maxCx = (Math.max(a.x(), b.x()) + reach) >> 4;
            int minCz = (Math.min(a.z(), b.z()) - reach) >> 4;
            int maxCz = (Math.max(a.z(), b.z()) + reach) >> 4;
            // Walk outward from the start of the leg so the nearest chunks load first.
            List<long[]> inRange = new ArrayList<>();
            for (int cx = minCx; cx <= maxCx; cx++) {
                for (int cz = minCz; cz <= maxCz; cz++) {
                    int centreX = (cx << 4) + 8;
                    int centreZ = (cz << 4) + 8;
                    if (GridAStar.distanceToSegment(centreX, centreZ, a, b) <= reach + CHUNK_REACH) {
                        long along = (long) ((centreX - a.x()) * (double) (b.x() - a.x())
                                + (centreZ - a.z()) * (double) (b.z() - a.z()));
                        inRange.add(new long[]{along, chunkKey(cx, cz)});
                    }
                }
            }
            inRange.sort((p, q) -> Long.compare(p[0], q[0]));
            for (long[] entry : inRange) chunks.add(entry[1]);
        }
        return chunks;
    }

    /** A point in block space, centred on the block. */
    public record Edge(double x, double z, int nodeIndex) {}

    /**
     * Left and right road edges for each route block, for the full-width outline preview.
     * The sideways direction at each block comes from its neighbours, so corners stay smooth.
     */
    public static List<Edge> edges(List<RoutePlan.Node> nodes, int width) {
        List<Edge> edges = new ArrayList<>(nodes.size() * 2);
        double offset = PathWidths.halfWidth(width) + 0.5;
        for (int i = 0; i < nodes.size(); i++) {
            RoutePlan.Node before = nodes.get(Math.max(0, i - 1));
            RoutePlan.Node after = nodes.get(Math.min(nodes.size() - 1, i + 1));
            double dx = after.x() - before.x();
            double dz = after.z() - before.z();
            double len = Math.hypot(dx, dz);
            if (len == 0) {
                dx = 1;
                dz = 0;
                len = 1;
            }
            double px = -dz / len * offset;
            double pz = dx / len * offset;
            RoutePlan.Node node = nodes.get(i);
            double cx = node.x() + 0.5;
            double cz = node.z() + 0.5;
            edges.add(new Edge(cx + px, cz + pz, i));
            edges.add(new Edge(cx - px, cz - pz, i));
        }
        return edges;
    }
}
