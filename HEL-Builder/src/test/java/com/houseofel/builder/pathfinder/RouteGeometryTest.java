package com.houseofel.builder.pathfinder;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RouteGeometryTest {

    private static GridAStar.Point p(int x, int z) {
        return new GridAStar.Point(x, z);
    }

    @Test
    void routeLengthIsTheStraightLineSum() {
        assertEquals(0, RouteGeometry.straightLength(List.of(p(0, 0))));
        assertEquals(5, RouteGeometry.straightLength(List.of(p(0, 0), p(3, 4))), 1e-9);
        assertEquals(15, RouteGeometry.straightLength(List.of(p(0, 0), p(3, 4), p(3, 14))), 1e-9);
    }

    @Test
    void thousandBlockLimitIsOnTheSum() {
        List<GridAStar.Point> ok = List.of(p(0, 0), p(600, 0), p(600, 400));
        List<GridAStar.Point> tooLong = List.of(p(0, 0), p(600, 0), p(600, 401));
        assertTrue(RouteGeometry.straightLength(ok) <= RoutePlanner.MAX_ROUTE_LENGTH);
        assertTrue(RouteGeometry.straightLength(tooLong) > RoutePlanner.MAX_ROUTE_LENGTH);
    }

    @Test
    void chunkKeysRoundTripIncludingNegatives() {
        for (int[] c : new int[][]{{0, 0}, {-1, 5}, {7, -9}, {-1875000, 1875000}}) {
            long key = RouteGeometry.chunkKey(c[0], c[1]);
            assertEquals(c[0], RouteGeometry.chunkX(key));
            assertEquals(c[1], RouteGeometry.chunkZ(key));
        }
    }

    @Test
    void corridorChunksCoverEverythingTheSearchCanRead() {
        GridAStar.Point a = p(0, 0);
        GridAStar.Point b = p(200, 50);
        int width = 7;
        Set<Long> chunks = RouteGeometry.corridorChunks(List.of(a, b), width);
        int reach = RoutePlanner.corridorFor(RouteGeometry.distance(a, b)) + PathWidths.halfWidth(width);
        for (int x = -60; x <= 260; x++) {
            for (int z = -60; z <= 110; z++) {
                if (GridAStar.distanceToSegment(x, z, a, b) <= reach) {
                    assertTrue(chunks.contains(RouteGeometry.chunkKey(x >> 4, z >> 4)), "column " + x + "," + z);
                }
            }
        }
        assertFalse(chunks.contains(RouteGeometry.chunkKey(0, 20)), "far-off chunks aren't loaded");
    }

    @Test
    void edgesSitHalfAWidthEitherSideOfTheLine() {
        List<RoutePlan.Node> nodes = List.of(
                new RoutePlan.Node(0, 0, 64, 64, HeightProfile.Kind.PATH, true),
                new RoutePlan.Node(1, 0, 64, 64, HeightProfile.Kind.PATH, false),
                new RoutePlan.Node(2, 0, 64, 64, HeightProfile.Kind.PATH, true));
        List<RouteGeometry.Edge> edges = RouteGeometry.edges(nodes, 5);
        assertEquals(6, edges.size());
        RouteGeometry.Edge left = edges.get(2);
        RouteGeometry.Edge right = edges.get(3);
        assertEquals(1.5, left.x(), 1e-9);
        assertEquals(1.5, right.x(), 1e-9);
        assertEquals(5.0, Math.abs(left.z() - right.z()), 1e-9, "5 wide edge to edge");
        assertEquals(0.5, (left.z() + right.z()) / 2, 1e-9, "centred on the block");
    }
}
