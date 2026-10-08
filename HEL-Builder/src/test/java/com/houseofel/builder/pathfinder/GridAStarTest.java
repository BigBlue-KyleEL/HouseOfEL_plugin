package com.houseofel.builder.pathfinder;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GridAStarTest {

    private static final GridAStar.Point A = new GridAStar.Point(0, 0);
    private static final GridAStar.Point B = new GridAStar.Point(40, 0);

    @Test
    void flatGroundGoesStraight() {
        GridAStar.Result result = GridAStar.find(new TestTerrain(-60, -60, 100, 60), A, B, 0, 16, 100_000);
        assertTrue(result.found());
        List<GridAStar.Point> path = result.path();
        assertEquals(A, path.getFirst());
        assertEquals(B, path.getLast());
        assertEquals(41, path.size(), "a straight 40-block line is 41 blocks");
        assertTrue(path.stream().allMatch(p -> p.z() == 0));
    }

    @Test
    void diagonalStepsAreUsed() {
        GridAStar.Point goal = new GridAStar.Point(20, 20);
        GridAStar.Result result = GridAStar.find(new TestTerrain(-40, -40, 60, 60), A, goal, 0, 16, 100_000);
        assertTrue(result.found());
        assertEquals(21, result.path().size(), "pure diagonal");
    }

    @Test
    void goesThroughTheGapInAWall() {
        TestTerrain terrain = new TestTerrain(-60, -60, 100, 60)
                .wallAlongZ(20, -30, 4).wallAlongZ(20, 6, 30); // gap at z = 5
        GridAStar.Result result = GridAStar.find(terrain, A, B, 0, 16, 100_000);
        assertTrue(result.found());
        assertTrue(result.path().contains(new GridAStar.Point(20, 5)), "the only way through");
    }

    @Test
    void aOneBlockGapIsTooNarrowForAWideRoad() {
        TestTerrain terrain = new TestTerrain(-60, -60, 100, 60)
                .wallAlongZ(20, -40, 4).wallAlongZ(20, 6, 40); // gap at z = 5, wall spans the whole corridor
        GridAStar.Result narrow = GridAStar.find(terrain, A, B, 0, 16, 100_000);
        GridAStar.Result wide = GridAStar.find(terrain, A, B, 1, 16, 100_000);
        assertTrue(narrow.found(), "a 1-wide trail fits");
        assertFalse(wide.found(), "a 3-wide road doesn't");
        assertEquals("no-route", wide.reason());
    }

    @Test
    void wideRoadKeepsItsWholeWidthClearOfBuilds() {
        TestTerrain terrain = new TestTerrain(-60, -60, 100, 60).obstacle(20, 1); // a fence post beside the line
        GridAStar.Result result = GridAStar.find(terrain, A, B, 1, 16, 100_000);
        assertTrue(result.found());
        for (GridAStar.Point p : result.path()) {
            assertFalse(Math.abs(p.x() - 20) <= 1 && Math.abs(p.z() - 1) <= 1,
                    "no centre block within half a width of the post: " + p);
        }
    }

    @Test
    void stuckReportsTheClosestPointReached() {
        TestTerrain terrain = new TestTerrain(-60, -60, 100, 60).wallAlongZ(25, -60, 60);
        GridAStar.Result result = GridAStar.find(terrain, A, B, 0, 16, 100_000);
        assertFalse(result.found());
        assertEquals(24, result.stuckAt().x(), "got as far as the wall");
    }

    @Test
    void blockedWaypointIsNamed() {
        TestTerrain terrain = new TestTerrain(-60, -60, 100, 60).obstacle(40, 0);
        GridAStar.Result result = GridAStar.find(terrain, A, B, 0, 16, 100_000);
        assertEquals("blocked-goal", result.reason());
        assertEquals(B, result.stuckAt());
    }

    @Test
    void searchStaysInsideTheCorridor() {
        // The only gap is 30 blocks off the line: outside a 16-block corridor.
        TestTerrain terrain = new TestTerrain(-80, -80, 120, 80)
                .wallAlongZ(20, -80, 29).wallAlongZ(20, 31, 80);
        assertFalse(GridAStar.find(terrain, A, B, 0, 16, 100_000).found());
        assertTrue(GridAStar.find(terrain, A, B, 0, 40, 100_000).found());
    }

    @Test
    void nodeCapStopsTheSearch() {
        GridAStar.Result result = GridAStar.find(new TestTerrain(-60, -60, 100, 60), A, B, 0, 16, 5);
        assertFalse(result.found());
        assertEquals("node-cap", result.reason());
    }

    @Test
    void unknownTerrainIsImpassable() {
        // The terrain ends at x = 30: the goal is in unknown (unloaded / past-the-border) ground.
        GridAStar.Result result = GridAStar.find(new TestTerrain(-60, -60, 30, 60), A, B, 0, 16, 100_000);
        assertFalse(result.found());
    }

    @Test
    void windsRoundAHillRatherThanClimbingIt() {
        TestTerrain terrain = new TestTerrain(-60, -60, 100, 60);
        // A steep 12-high mound on the straight line, flat ground either side of it.
        for (int x = 15; x <= 25; x++) {
            for (int z = -4; z <= 4; z++) terrain.ground(x, z, 76);
        }
        GridAStar.Result result = GridAStar.find(terrain, A, B, 0, 16, 200_000);
        assertTrue(result.found());
        assertTrue(result.path().stream().noneMatch(p -> p.x() >= 15 && p.x() <= 25 && Math.abs(p.z()) <= 4),
                "goes round the mound");
    }

    @Test
    void steepMovesCostFarMoreThanGentleOnes() {
        double flat = GridAStar.moveCost(false, 64, 64, false);
        double one = GridAStar.moveCost(false, 64, 65, false);
        double three = GridAStar.moveCost(false, 64, 67, false);
        assertEquals(1.0, flat);
        assertTrue(one > flat);
        assertTrue(three > 3 * one, "a cliff is much worse than three gentle steps");
        assertTrue(GridAStar.moveCost(false, 64, 64, true) > flat, "water costs extra");
    }
}
