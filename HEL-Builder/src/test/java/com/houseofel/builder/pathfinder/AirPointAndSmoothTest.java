package com.houseofel.builder.pathfinder;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Kyle, 2026-10-09: a 5-wide Direct road up a peak was unwalkable at the top (column heights);
 * and Phase B — points in the air, bridged to, with a lookout platform at an air end.
 */
class AirPointAndSmoothTest {

    private static GridAStar.Point p(int x, int z) {
        return new GridAStar.Point(x, z);
    }

    /** Side-by-side road columns more than a block apart, ignoring the cliff at a ladder. */
    private static int drops(RoutePlan plan, int width) {
        List<RoutePlan.Node> nodes = plan.nodes();
        RoadFootprint fp = RoadFootprint.of(nodes, width);
        int bad = 0;
        for (RoadFootprint.Cell c : fp.cells()) {
            for (int[] d : new int[][]{{1, 0}, {0, 1}}) {
                RoadFootprint.Cell n = fp.at(c.x() + d[0], c.z() + d[1]);
                if (n == null) continue;
                // The cliff beside a ladder is a real drop (railed in game), as is the ladder itself.
                boolean ladder = false;
                for (int k = Math.max(1, Math.min(c.node(), n.node()) - 3); k <= Math.min(nodes.size() - 1, Math.max(c.node(), n.node()) + 3); k++) {
                    ladder |= RoutePlan.ladderBefore(nodes, k);
                }
                if (!ladder && Math.abs(c.walkwayY() - n.walkwayY()) >= 2) bad++;
            }
        }
        return bad;
    }

    /** A cone-shaped peak at (0, 0), top 120, falling one block per block. */
    private static TerrainView cone() {
        return (x, z) -> (Math.abs(x) > 120 || Math.abs(z) > 120) ? null
                : new TerrainColumn(120 - (int) Math.round(Math.hypot(x, z)), TerrainColumn.NO_WATER, false);
    }

    // --- Column heights --------------------------------------------------------------------

    @Test
    void wideRoadsUpAPeakHaveNoStepTooHighAnywhereAcrossTheWidth() {
        List<List<GridAStar.Point>> routes = List.of(
                List.of(p(-50, -30), p(0, 0)),
                List.of(p(-40, -40), p(0, 0), p(40, -10)),
                List.of(p(-40, -40), p(-30, -20), p(-15, -25), p(-10, -8), p(0, 0)));
        for (PathClimb climb : PathClimb.values()) {
            for (int width : new int[]{3, 5, 7}) {
                for (List<GridAStar.Point> points : routes) {
                    RoutePlanner.Outcome outcome = RoutePlanner.plan(points, width, cone(), climb);
                    assertTrue(outcome.ok(), outcome.failure());
                    int drops = drops(outcome.plan(), width);
                    // Gentle's hairpins can put two legs side by side at different heights (railed).
                    assertTrue(climb == PathClimb.GENTLE ? drops <= 15 : drops == 0,
                            climb + " width " + width + " via " + points + ": " + drops + " drops");
                }
            }
        }
    }

    @Test
    void beforeTheFixADiagonalClimbHadDrops() {
        RoutePlan plan = RoutePlanner.plan(List.of(p(-50, -30), p(0, 0)), 5, cone(), PathClimb.DIRECT).plan();
        RoadFootprint old = RoadFootprint.of(plan.nodes(), 5, false);
        int bad = 0;
        for (RoadFootprint.Cell c : old.cells()) {
            RoadFootprint.Cell n = old.at(c.x() + 1, c.z());
            if (n != null && Math.abs(c.walkwayY() - n.walkwayY()) >= 2) bad++;
        }
        assertTrue(bad > 0, "nearest-block heights left steps of two");
    }

    @Test
    void routeBlocksKeepTheirPlannedHeight() {
        RoutePlan plan = RoutePlanner.plan(List.of(p(-50, -30), p(0, 0)), 5, cone(), PathClimb.DIRECT).plan();
        RoadFootprint fp = RoadFootprint.of(plan.nodes(), 5);
        for (RoutePlan.Node n : plan.nodes()) assertEquals(n.walkwayY(), fp.at(n.x(), n.z()).walkwayY());
    }

    @Test
    void straighteningRemovesAWiggle() {
        boolean[] passable = new boolean[100];
        Arrays.fill(passable, true);
        List<GridAStar.Point> wiggle = List.of(p(0, 0), p(1, 0), p(1, 1), p(0, 1), p(0, 2), p(0, 3));
        List<GridAStar.Point> out = GridAStar.straighten(wiggle, passable, 10, 0, 0);
        assertEquals(List.of(p(0, 0), p(0, 1), p(0, 2), p(0, 3)), out, "came back beside (0,0): step straight there");
    }

    @Test
    void dropRailOnTheHighSideOfAWallButNeverOnTheRouteItself() {
        // Two parallel legs, the near one at 64, the far one at 68, side by side.
        List<RoutePlan.Node> nodes = new ArrayList<>();
        for (int x = 0; x <= 10; x++) nodes.add(new RoutePlan.Node(x, 0, 64, 64, HeightProfile.Kind.PATH, x == 0));
        nodes.add(new RoutePlan.Node(10, 1, 65, 65, HeightProfile.Kind.PATH, false));
        nodes.add(new RoutePlan.Node(10, 2, 66, 66, HeightProfile.Kind.PATH, false));
        for (int x = 10; x >= 0; x--) nodes.add(new RoutePlan.Node(x, 3, 68, 68, HeightProfile.Kind.PATH, x == 0));
        RoadFootprint fp = RoadFootprint.of(nodes, 3);
        RoadSurface surface = new RoadSurface(PathStyle.COBBLE_ROAD, 3, nodes, fp);
        RoadFootprint.Cell high = fp.at(3, 2);
        assertNotNull(high);
        assertTrue(high.walkwayY() - fp.at(3, 1).walkwayY() >= 2, "a wall between the legs");
        assertTrue(surface.dropRail(high), "the high side gets a railing");
        assertFalse(surface.dropRail(fp.at(3, 3)), "never on the route block itself");
        assertFalse(surface.dropRail(fp.at(3, 1)), "nor on the low side");
    }

    // --- Air points (Phase B) --------------------------------------------------------------

    @Test
    void aPinnedHeightIsMetExactlyAndTheWayThereIsBridged() {
        int n = 30;
        int[] ground = new int[n];
        Arrays.fill(ground, 64);
        int[] water = new int[n];
        Arrays.fill(water, TerrainColumn.NO_WATER);
        int[] pinned = new int[n];
        Arrays.fill(pinned, HeightProfile.FREE);
        pinned[n - 1] = 75;
        HeightProfile.Result r = HeightProfile.solve(ground, water, HeightProfile.Rules.DEFAULT, null, pinned);
        assertNotNull(r);
        assertEquals(75, r.walkwayY()[n - 1]);
        assertEquals(HeightProfile.Kind.BRIDGE, r.kind()[n - 1]);
        for (int i = 1; i < n; i++) assertTrue(Math.abs(r.walkwayY()[i] - r.walkwayY()[i - 1]) <= 1);
    }

    @Test
    void aPinTooHighToReachIsRefused() {
        int[] ground = new int[5];
        Arrays.fill(ground, 64);
        int[] water = new int[5];
        Arrays.fill(water, TerrainColumn.NO_WATER);
        int[] pinned = {HeightProfile.GROUNDED, HeightProfile.FREE, HeightProfile.FREE, HeightProfile.FREE, 90};
        assertNull(HeightProfile.solve(ground, water, HeightProfile.Rules.DEFAULT, null, pinned));
    }

    /** A clifftop at 80 for x < 20, a valley at 50 beyond. */
    private static TerrainView cliffEdge() {
        return (x, z) -> (Math.abs(z) > 40 || x < -10 || x > 80) ? null
                : new TerrainColumn(x < 20 ? 80 : 50, TerrainColumn.NO_WATER, false);
    }

    @Test
    void aRoadOffACliffToAnAirPointEndsInARailedLookout() {
        List<Integer> air = new ArrayList<>(Arrays.asList(null, 80));
        RoutePlanner.Outcome outcome = RoutePlanner.plan(List.of(p(0, 0), p(35, 0)), 3, cliffEdge(), PathClimb.GENTLE, air);
        assertTrue(outcome.ok(), outcome.failure());
        List<RoutePlan.Node> nodes = outcome.plan().nodes();
        RoutePlan.Node end = nodes.getLast();
        assertEquals(80, end.walkwayY(), "level with the clifftop where the player stood");
        assertEquals(HeightProfile.Kind.BRIDGE, end.kind());
        assertTrue(RoadFootprint.isPlatformEnd(nodes, nodes.size() - 1));
        RoadFootprint fp = RoadFootprint.of(nodes, 3);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) assertNotNull(fp.at(end.x() + dx, end.z() + dz), "platform at " + dx + "," + dz);
        }
        DeckLayout deck = new DeckLayout(PathStyle.STONE_BRICK_AVENUE, 3, nodes, fp);
        assertNotNull(deck.railAt(end.x() + 3, end.z()), "railed across the far end");
        assertNotNull(deck.railAt(end.x(), end.z() + 3), "and along the sides");
        assertNull(deck.railAt(nodes.getFirst().x() - 2, nodes.getFirst().z()), "a ground start stays open");
    }

    @Test
    void anAirPointMidRouteIsBridgedToAndTheRoadCarriesOn() {
        // Clifftop to clifftop across a valley, through an air point in the middle.
        TerrainView valley = (x, z) -> (Math.abs(z) > 40 || x < -10 || x > 90) ? null
                : new TerrainColumn(x < 20 || x > 60 ? 80 : 40, TerrainColumn.NO_WATER, false);
        List<Integer> air = new ArrayList<>(Arrays.asList(null, 80, null));
        RoutePlanner.Outcome outcome = RoutePlanner.plan(List.of(p(0, 0), p(40, 0), p(80, 0)), 3, valley, PathClimb.DIRECT, air);
        assertTrue(outcome.ok(), outcome.failure());
        RoutePlan.Node mid = outcome.plan().nodes().stream().filter(n -> n.x() == 40 && n.z() == 0).findFirst().orElseThrow();
        assertEquals(80, mid.walkwayY());
        assertEquals(1, outcome.plan().stats().bridges(), "one bridge right across");
        assertFalse(RoadFootprint.isPlatformEnd(outcome.plan().nodes(), outcome.plan().nodes().size() - 1));
    }

    @Test
    void anUnreachableAirPointIsRefusedWithItsCoordinates() {
        List<Integer> air = new ArrayList<>(Arrays.asList(null, 120));
        RoutePlanner.Outcome outcome = RoutePlanner.plan(List.of(p(0, 0), p(10, 0)), 3, cliffEdge(), PathClimb.GENTLE, air);
        assertFalse(outcome.ok());
        assertTrue(outcome.failure().contains("(10, 120, 0)"), outcome.failure());
    }

    // --- Clipping (Kyle, 2026-10-11: "spiky — these could have been flat") ---------------

    @Test
    void aShortBumpIsFlattenedButAWideRiseStays() {
        int[] ground = new int[30];
        Arrays.fill(ground, 64);
        for (int i = 10; i < 13; i++) ground[i] = 65; // a 3-block bump
        for (int i = 20; i < 30; i++) ground[i] = 65; // a real rise that stays up
        int[] water = new int[30];
        Arrays.fill(water, TerrainColumn.NO_WATER);
        int[] w = HeightProfile.solve(ground, water, HeightProfile.Rules.DEFAULT).walkwayY();
        for (int i = 9; i < 14; i++) assertEquals(64, w[i], "bump clipped at " + i);
        assertEquals(65, w[25], "the rise is kept");
    }

    @Test
    void aRidgeColumnIsNeverAStair() {
        // 64, 65, 64 along the road: the middle is lower on both sides, so not a stair either way.
        List<RoutePlan.Node> nodes = new ArrayList<>();
        int[] heights = {64, 64, 64, 65, 64, 64, 64};
        for (int x = 0; x < heights.length; x++) {
            nodes.add(new RoutePlan.Node(x, 0, heights[x], heights[x], HeightProfile.Kind.PATH, x == 0));
        }
        RoadFootprint fp = RoadFootprint.of(nodes, 1, false);
        RoadSurface surface = new RoadSurface(PathStyle.COBBLE_ROAD, 1, nodes, fp);
        assertNull(surface.at(fp.at(3, 0)).stairFacing(), "a ridge stays a plain block");
        assertNotNull(surface.at(fp.at(2, 0)).slabAbove(), "a half-step up onto it from one side");
        assertNotNull(surface.at(fp.at(4, 0)).slabAbove(), "and from the other");
    }
}
