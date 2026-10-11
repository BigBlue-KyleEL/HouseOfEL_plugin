package com.houseofel.builder.pathfinder;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Phase A (Kyle, 2026-10-09): ravines bridged, and the Gentle / Direct climb. */
class PathClimbTest {

    private static GridAStar.Point p(int x, int z) {
        return new GridAStar.Point(x, z);
    }

    private static int maxAbsZ(RoutePlan plan) {
        return plan.nodes().stream().mapToInt(n -> Math.abs(n.z())).max().orElse(0);
    }

    private static RoutePlan plan(List<GridAStar.Point> points, int width, TerrainView terrain, PathClimb climb) {
        RoutePlanner.Outcome outcome = RoutePlanner.plan(points, width, terrain, climb);
        assertTrue(outcome.ok(), outcome.failure());
        return outcome.plan();
    }

    // --- Ravines ---------------------------------------------------------------------------

    /** Flat at 64; a ravine 10 wide and 40 deep across the way, open only past z = 35. */
    private static TerrainView ravine() {
        return (x, z) -> {
            if (x < -60 || x > 260 || z < -70 || z > 70) return null;
            boolean inRavine = x >= 95 && x <= 104 && z <= 35;
            return new TerrainColumn(inRavine ? 24 : 64, TerrainColumn.NO_WATER, false);
        };
    }

    @Test
    void beforePhaseAARavineWasWalkedRound() {
        RoutePlanner.Outcome legacy = RoutePlanner.plan(List.of(p(0, 0), p(200, 0)), 3, ravine());
        assertTrue(legacy.ok());
        assertTrue(maxAbsZ(legacy.plan()) >= 36, "went round the end of the ravine");
    }

    @Test
    void bothClimbsBridgeTheRavineWhenGoingRoundIsLong() {
        for (PathClimb climb : PathClimb.values()) {
            RoutePlan plan = plan(List.of(p(0, 0), p(200, 0)), 3, ravine(), climb);
            assertTrue(maxAbsZ(plan) < 10, climb + " went straight across, max |z| " + maxAbsZ(plan));
            assertEquals(1, plan.stats().bridges(), climb + ": one bridge");
            for (RoutePlan.Node n : plan.nodes()) {
                if (n.x() >= 95 && n.x() <= 104) assertEquals(HeightProfile.Kind.BRIDGE, n.kind(), climb + " at " + n);
            }
        }
    }

    @Test
    void closingFillsANarrowGapButNotAHillsideOrACliffEdge() {
        int w = 40;
        int[] heights = new int[w];
        boolean[] known = new boolean[w];
        Arrays.fill(known, true);
        for (int x = 0; x < w; x++) heights[x] = x < 10 ? 64 : x < 16 ? 30 : x < 25 ? 64 : 90; // gap, then a cliff up
        int[] closed = GridAStar.closing(heights, known, w, 1, 12);
        for (int x = 10; x < 16; x++) assertEquals(64, closed[x], "gap filled to the rim at " + x);
        for (int x = 16; x < 25; x++) assertEquals(64, closed[x], "the ground past it untouched at " + x);
        for (int x = 25; x < w; x++) assertEquals(90, closed[x], "the clifftop untouched at " + x);
    }

    // --- Gentle vs Direct ------------------------------------------------------------------

    /** Flat at 64 to x = 20, then rising one block per block to 104 at x = 60, then flat. */
    private static TerrainView steepHill() {
        return (x, z) -> {
            if (x < -10 || x > 110 || z < -45 || z > 45) return null;
            return new TerrainColumn(64 + Math.clamp(x - 20, 0, 40), TerrainColumn.NO_WATER, false);
        };
    }

    @Test
    void directGoesStraightUpTheHill() {
        RoutePlan plan = plan(List.of(p(0, 0), p(100, 0)), 3, steepHill(), PathClimb.DIRECT);
        assertTrue(maxAbsZ(plan) <= 2, "straight, max |z| " + maxAbsZ(plan));
    }

    @Test
    void gentleZigZagsUpTheSameHill() {
        RoutePlan plan = plan(List.of(p(0, 0), p(100, 0)), 3, steepHill(), PathClimb.GENTLE);
        assertTrue(maxAbsZ(plan) >= 10, "traverses across the slope, max |z| " + maxAbsZ(plan));
        // At least one switchback: the road turns back across the slope on the climb.
        int reversals = 0;
        int lastDir = 0;
        for (int i = 1; i < plan.nodes().size(); i++) {
            RoutePlan.Node a = plan.nodes().get(i - 1);
            RoutePlan.Node b = plan.nodes().get(i);
            if (b.x() < 20 || b.x() > 60) continue;
            int dir = Integer.signum(b.z() - a.z());
            if (dir == 0) continue;
            if (lastDir != 0 && dir != lastDir) reversals++;
            lastDir = dir;
        }
        assertTrue(reversals >= 1, "switchbacks: " + reversals);
        RoutePlan direct = plan(List.of(p(0, 0), p(100, 0)), 3, steepHill(), PathClimb.DIRECT);
        assertTrue(plan.stats().length() > direct.stats().length() * 1.5, "the gentle road is much longer");
        assertEquals(0, plan.stats().ladders());
        System.out.println("Gentle hill: " + plan.stats() + "\nDirect hill: " + direct.stats());
    }

    @Test
    void gentlePlansAFullLengthRouteQuickly() {
        TerrainView rough = (x, z) -> {
            int y = 70 + (int) Math.round(8 * Math.sin(x / 23.0) + 5 * Math.cos(z / 17.0) + 3 * Math.sin((x + z) / 7.0));
            return new TerrainColumn(y, TerrainColumn.NO_WATER, false);
        };
        long started = System.nanoTime();
        RoutePlanner.Outcome outcome = RoutePlanner.plan(List.of(p(0, 0), p(500, 120), p(970, 0)), 5, rough, PathClimb.GENTLE);
        long millis = (System.nanoTime() - started) / 1_000_000;
        assertTrue(outcome.ok(), outcome.failure());
        assertTrue(millis < 15_000, "planned in " + millis + " ms");
        System.out.println("Gentle 1,000-block plan in " + millis + " ms");
    }

    // --- Ladders ---------------------------------------------------------------------------

    /** Flat at 64, a sheer cliff up to 84 at x = 30. */
    private static TerrainView cliff() {
        return (x, z) -> {
            if (x < -10 || x > 70 || z < -30 || z > 30) return null;
            return new TerrainColumn(x >= 30 ? 84 : 64, TerrainColumn.NO_WATER, false);
        };
    }

    @Test
    void directClimbsACliffByLadderInFlightsWithLandings() {
        RoutePlan plan = plan(List.of(p(0, 0), p(60, 0)), 3, cliff(), PathClimb.DIRECT);
        List<RoutePlan.Node> nodes = plan.nodes();
        // 20 up a sheer cliff: climbed mostly by ladder (one flight can take it all now).
        assertTrue(plan.stats().ladders() >= 1 && plan.stats().ladderBlocks() >= 12, "climbed mostly by ladder: " + plan.stats());
        int lastLadder = -100;
        for (int i = 1; i < nodes.size(); i++) {
            if (!RoutePlan.ladderBefore(nodes, i)) continue;
            RoutePlan.Node a = nodes.get(i - 1);
            RoutePlan.Node b = nodes.get(i);
            int rise = Math.abs(b.walkwayY() - a.walkwayY());
            assertTrue(rise >= 2 && rise <= HeightProfile.Rules.DIRECT.ladderMax(), "flight of " + rise);
            assertTrue(a.x() == b.x() || a.z() == b.z(), "a ladder hangs on a face, not a corner");
            assertTrue(i - lastLadder >= 3, "a landing of two blocks between flights");
            lastLadder = i;
        }
    }

    @Test
    void gentleNeverUsesLadders() {
        RoutePlan plan = plan(List.of(p(0, 0), p(60, 0)), 3, cliff(), PathClimb.GENTLE);
        assertEquals(0, plan.stats().ladders());
        for (int i = 1; i < plan.nodes().size(); i++) {
            assertTrue(Math.abs(plan.nodes().get(i).walkwayY() - plan.nodes().get(i - 1).walkwayY()) <= 1);
        }
    }

    @Test
    void stairsStillWinWhereTheyFit() {
        // A 1-in-1 slope: Direct climbs it as a staircase, no ladders.
        int[] ground = new int[30];
        for (int i = 0; i < ground.length; i++) ground[i] = 64 + Math.clamp(i - 5, 0, 15);
        int[] water = new int[ground.length];
        Arrays.fill(water, TerrainColumn.NO_WATER);
        boolean[] side = new boolean[ground.length];
        Arrays.fill(side, true);
        HeightProfile.Result result = HeightProfile.solve(ground, water, HeightProfile.Rules.DIRECT, side);
        for (int i = 1; i < ground.length; i++) {
            assertTrue(Math.abs(result.walkwayY()[i] - result.walkwayY()[i - 1]) <= 1, "no ladder at " + i);
        }
    }

    @Test
    void laddersNeverInWaterButCanClimbToAPointInTheAir() {
        int[] ground = {64, 64, 80, 80};
        int[] water = {TerrainColumn.NO_WATER, 63, TerrainColumn.NO_WATER, TerrainColumn.NO_WATER};
        assertFalse(HeightProfile.ladderFits(ground, water, 2, 64, 70, 3), "foot in water");
        int[] dry = {TerrainColumn.NO_WATER, TerrainColumn.NO_WATER, TerrainColumn.NO_WATER, TerrainColumn.NO_WATER};
        assertTrue(HeightProfile.ladderFits(ground, dry, 2, 64, 72, 3));
        // Kyle, 2026-10-11: Direct climbs to air points by ladder too; the job builds the wall behind it.
        assertTrue(HeightProfile.ladderFits(ground, dry, 2, 64, 82, 3), "top above the ground: a built wall backs it");
        assertTrue(HeightProfile.ladderFits(new int[]{50, 80}, new int[]{TerrainColumn.NO_WATER, TerrainColumn.NO_WATER},
                1, 64, 72, 3), "foot on a deck over a drop");
    }

    @Test
    void ladderShowsAsAColumnOfStepMarkers() {
        List<RoutePlan.Node> nodes = List.of(
                new RoutePlan.Node(0, 0, 64, 64, HeightProfile.Kind.PATH, true),
                new RoutePlan.Node(1, 0, 64, 64, HeightProfile.Kind.PATH, false),
                new RoutePlan.Node(2, 0, 70, 70, HeightProfile.Kind.PATH, true));
        var stakes = RouteStakes.line(nodes, i -> nodes.get(i).walkwayY());
        long column = stakes.stream().filter(s -> s.x() == 1.5 && s.y() > 64 && s.y() < 70).count();
        assertEquals(5, column, "rungs 65..69 marked in the foot's column");
        assertTrue(stakes.stream().filter(s -> s.y() > 64 && s.y() < 70).allMatch(s -> s.group() == 1),
                "retired with the foot block");
    }

    @Test
    void climbNamesRoundTrip() {
        for (PathClimb climb : PathClimb.values()) assertEquals(climb, PathClimb.fromAction(climb.name().toLowerCase()));
    }

    @Test
    void directReachesAnAirPointHighAboveTheLastByLadder() {
        // Kyle, 2026-10-11: an air point 9 above the one before, 5 blocks out.
        TerrainView valley = (x, z) -> (Math.abs(z) > 40 || x < -10 || x > 60) ? null
                : new TerrainColumn(40, TerrainColumn.NO_WATER, false);
        List<Integer> air = new java.util.ArrayList<>(java.util.Arrays.asList(70, 79));
        RoutePlanner.Outcome direct = RoutePlanner.plan(List.of(p(0, 0), p(5, 0)), 3, valley, PathClimb.DIRECT, air);
        assertTrue(direct.ok(), direct.failure());
        assertEquals(79, direct.plan().nodes().getLast().walkwayY());
        assertTrue(direct.plan().stats().ladders() >= 1, "climbed by ladder");
        assertFalse(RoutePlanner.plan(List.of(p(0, 0), p(5, 0)), 3, valley, PathClimb.GENTLE, air).ok(),
                "Gentle can't — a block a block");
    }

    // --- The check while marking (Kyle, 2026-10-11: refuse a bad point when it's set) -----

    private static List<TerrainColumn> flat(int n, int ground, boolean waterInMiddle) {
        List<TerrainColumn> columns = new java.util.ArrayList<>();
        for (int i = 0; i < n; i++) {
            boolean wet = waterInMiddle && i > 0 && i < n - 1;
            columns.add(new TerrainColumn(wet ? ground - 3 : ground, wet ? ground : TerrainColumn.NO_WATER, false));
        }
        return columns;
    }

    private static boolean[] straight(int n) {
        boolean[] side = new boolean[n];
        java.util.Arrays.fill(side, 1, n, true);
        return side;
    }

    @Test
    void directCanClimbAWallOfLaddersRightNextToTheLastPoint() {
        // 13 up, one block away: a single tall ladder on a wall Carthus builds.
        assertNull(RoutePlanner.legProblem(flat(2, 40, false), straight(2), 70, 83, HeightProfile.Rules.DIRECT));
    }

    @Test
    void gentleRefusesItOnTheSpotAndSaysWhy() {
        String why = RoutePlanner.legProblem(flat(2, 40, false), straight(2), 70, 83, HeightProfile.Rules.DEFAULT);
        assertNotNull(why);
        assertTrue(why.contains("Gentle") && why.contains("13 blocks higher"), why);
    }

    @Test
    void aLadderCantStandInWater() {
        // Over a lake, from one air point to another far higher: no ladder in the water.
        String why = RoutePlanner.legProblem(flat(4, 62, true), straight(4), 70, 90, HeightProfile.Rules.DIRECT);
        assertNotNull(why);
        assertTrue(why.contains("water"), why);
    }

    @Test
    void twoGroundPointsAreNeverRefused() {
        assertNull(RoutePlanner.legProblem(flat(3, 40, false), straight(3), null, null, HeightProfile.Rules.DEFAULT));
    }
}
