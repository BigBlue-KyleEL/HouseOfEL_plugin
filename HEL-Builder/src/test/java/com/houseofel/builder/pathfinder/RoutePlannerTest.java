package com.houseofel.builder.pathfinder;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoutePlannerTest {

    private static GridAStar.Point p(int x, int z) {
        return new GridAStar.Point(x, z);
    }

    @Test
    void legsAreJoinedWithoutRepeatingTheWaypoint() {
        List<GridAStar.Point> points = List.of(p(0, 0), p(30, 0), p(30, 30));
        RoutePlanner.Outcome outcome = RoutePlanner.plan(points, 1, new TestTerrain(-80, -80, 120, 120));
        assertTrue(outcome.ok(), outcome.failure());
        List<RoutePlan.Node> nodes = outcome.plan().nodes();
        assertEquals(61, nodes.size(), "31 + 31 blocks, the shared corner counted once");
        Set<GridAStar.Point> seen = new HashSet<>();
        for (RoutePlan.Node node : nodes) assertTrue(seen.add(p(node.x(), node.z())), "no block twice");
        assertTrue(nodes.getFirst().waypoint());
        assertTrue(nodes.get(30).waypoint());
        assertTrue(nodes.getLast().waypoint());
        assertFalse(nodes.get(10).waypoint());
        assertEquals(60.0, outcome.plan().stats().length(), 1e-9);
    }

    @Test
    void riverCrossingIsCountedAsOneBridge() {
        TestTerrain terrain = new TestTerrain(-60, -60, 100, 60);
        for (int x = 18; x <= 22; x++) {
            for (int z = -60; z <= 60; z++) terrain.water(x, z, 58, 63);
        }
        RoutePlanner.Outcome outcome = RoutePlanner.plan(List.of(p(0, 0), p(40, 0)), 3, terrain);
        assertTrue(outcome.ok(), outcome.failure());
        RoutePlan.Stats stats = outcome.plan().stats();
        assertEquals(1, stats.bridges());
        assertEquals(5.0, stats.bridgeLength(), 1e-9, "five blocks of river, straight across");
        assertEquals(0, stats.stepStretches());
    }

    @Test
    void failureNamesTheLegAndTheCoordinates() {
        TestTerrain terrain = new TestTerrain(-60, -60, 100, 60).wallAlongZ(25, -60, 60);
        RoutePlanner.Outcome outcome = RoutePlanner.plan(List.of(p(0, 0), p(40, 0)), 1, terrain);
        assertFalse(outcome.ok());
        assertTrue(outcome.failure().contains("the start"), outcome.failure());
        assertTrue(outcome.failure().contains("(24, "), outcome.failure());
    }

    @Test
    void waypointOnABuildIsRefusedByName() {
        TestTerrain terrain = new TestTerrain(-60, -60, 100, 60).obstacle(20, 0);
        RoutePlanner.Outcome outcome = RoutePlanner.plan(List.of(p(0, 0), p(20, 0), p(40, 0)), 1, terrain);
        assertFalse(outcome.ok());
        assertTrue(outcome.failure().startsWith("Waypoint 2 at (20, 0)"), outcome.failure());
    }

    @Test
    void corridorGrowsWithTheLegButIsBounded() {
        assertEquals(16, RoutePlanner.corridorFor(10));
        assertEquals(25, RoutePlanner.corridorFor(100));
        assertEquals(40, RoutePlanner.corridorFor(1000));
    }

    @Test
    void statsReadTheClimbCutAndFill() {
        List<RoutePlan.Node> nodes = List.of(
                node(0, 64, 64, HeightProfile.Kind.PATH),
                node(1, 64, 65, HeightProfile.Kind.PATH),   // fill 1
                node(2, 66, 66, HeightProfile.Kind.STEPS),
                node(3, 70, 67, HeightProfile.Kind.STEPS),  // cut 3
                node(4, 67, 67, HeightProfile.Kind.PATH),
                node(5, 60, 66, HeightProfile.Kind.BRIDGE), // bridges don't count as fill
                node(6, 60, 66, HeightProfile.Kind.BRIDGE),
                node(7, 66, 66, HeightProfile.Kind.PATH));
        RoutePlan.Stats stats = RoutePlan.measure(nodes);
        assertEquals(3, stats.highestClimb(), "64 -> 67 in one climb");
        assertEquals(3, stats.deepestCut());
        assertEquals(1, stats.highestFill());
        assertEquals(1, stats.bridges());
        assertEquals(2.0, stats.bridgeLength(), 1e-9);
        assertEquals(1, stats.stepStretches());
        assertEquals(7.0, stats.length(), 1e-9);
    }

    @Test
    void fullLengthRouteOverRoughGroundPlansQuickly() {
        // Rolling hills, scattered builds and a river: the worst case Phase 1 accepts.
        TerrainView rough = (x, z) -> {
            boolean nearWaypoint = Math.abs(x) < 8 || Math.abs(x - 500) < 8 || Math.abs(x - 970) < 8;
            if (!nearWaypoint && Math.floorMod(x * 73 + z * 151, 97) == 0) {
                return new TerrainColumn(64, TerrainColumn.NO_WATER, true);
            }
            if (x >= 480 && x <= 492) return new TerrainColumn(55, 62, false);
            int y = 70 + (int) Math.round(8 * Math.sin(x / 23.0) + 5 * Math.cos(z / 17.0) + 3 * Math.sin((x + z) / 7.0));
            return new TerrainColumn(y, TerrainColumn.NO_WATER, false);
        };
        List<GridAStar.Point> points = List.of(p(0, 0), p(500, 120), p(970, 0));
        assertTrue(RouteGeometry.straightLength(points) <= RoutePlanner.MAX_ROUTE_LENGTH);
        long started = System.nanoTime();
        RoutePlanner.Outcome outcome = RoutePlanner.plan(points, 5, rough);
        long millis = (System.nanoTime() - started) / 1_000_000;
        assertTrue(outcome.ok(), outcome.failure());
        assertTrue(outcome.plan().stats().bridges() >= 1, "the river is bridged");
        // Runs off the main thread in game, so this is a sanity bound, not a tick budget.
        assertTrue(millis < 10_000, "planned in " + millis + " ms");
        System.out.println("1,000-block plan: " + outcome.plan().nodes().size() + " blocks in " + millis + " ms, "
                + outcome.plan().stats());
    }

    private static RoutePlan.Node node(int x, int ground, int walkway, HeightProfile.Kind kind) {
        return new RoutePlan.Node(x, 0, ground, walkway, kind, false);
    }
}
