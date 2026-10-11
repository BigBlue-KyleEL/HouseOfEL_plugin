package com.houseofel.builder.pathfinder;

import org.bukkit.block.BlockFace;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.houseofel.builder.pathfinder.HeightProfile.Kind.PATH;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Walks the finished road the way a player would (Kyle, 2026-10-09: a 1-wide diagonal climb
 * came out as corner-to-corner blocks too steep to walk, and slab-only climbs needed a jump
 * on every step). A player can step up half a block without jumping; a full block needs a
 * jump. Every route block must be reachable from the start using only half-steps.
 */
class RoadWalkabilityTest {

    private static final BlockFace[] SIDES = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST};

    /** A route profiled the way the planner does it, so STEPS are marked exactly as in game. */
    private static List<RoutePlan.Node> profiled(List<int[]> xz, int[] ground) {
        int[] water = new int[ground.length];
        java.util.Arrays.fill(water, TerrainColumn.NO_WATER);
        HeightProfile.Result p = HeightProfile.solve(ground, water, HeightProfile.Rules.DEFAULT);
        List<RoutePlan.Node> nodes = new ArrayList<>();
        for (int i = 0; i < xz.size(); i++) {
            nodes.add(new RoutePlan.Node(xz.get(i)[0], xz.get(i)[1], ground[i], p.walkwayY()[i], p.kind()[i],
                    i == 0 || i == xz.size() - 1));
        }
        return nodes;
    }

    /** Height a player stands at on this column's walking surface, entering or leaving it moving {@code dir}. */
    private static double surface(RoadSurface surface, RoadFootprint.Cell cell, BlockFace dir, boolean entering) {
        RoadSurface.Placement p = surface.at(cell);
        int h = surface.height(cell);
        if (p == null) p = surface.deckStair(cell); // a bridge deck: a stair where it steps up
        if (p == null) return surface.slabAbove(cell) != null ? h + 1.5 : h + 1; // a flat deck block
        if (p.slabAbove() != null) return h + 1.5;
        if (p.stairFacing() != null) {
            // A stair facing F: its low front is on the side away from F, its full back on F's side.
            boolean movingUp = dir == p.stairFacing();
            boolean movingDown = dir == p.stairFacing().getOppositeFace();
            if (entering) return movingUp ? h + 0.5 : h + 1;
            return movingDown ? h + 0.5 : h + 1;
        }
        return h + 1;
    }

    private static void assertWalkable(PathStyle style, int width, List<RoutePlan.Node> nodes) {
        RoadFootprint fp = RoadFootprint.of(nodes, width);
        RoadSurface surface = new RoadSurface(style, width, nodes, fp);
        RoadFootprint.Cell start = fp.at(nodes.getFirst().x(), nodes.getFirst().z());
        Set<Long> reached = new HashSet<>();
        ArrayDeque<RoadFootprint.Cell> queue = new ArrayDeque<>(List.of(start));
        while (!queue.isEmpty()) {
            RoadFootprint.Cell c = queue.poll();
            if (!reached.add(RoadFootprint.key(c.x(), c.z()))) continue;
            for (BlockFace dir : SIDES) {
                RoadFootprint.Cell n = fp.at(c.x() + dir.getModX(), c.z() + dir.getModZ());
                if (n == null) continue;
                double from = surface(surface, c, dir, false);
                double to = surface(surface, n, dir, true);
                if (to - from <= 0.5 + 1e-9) queue.add(n); // a step up of more than half a block needs a jump
            }
        }
        for (RoutePlan.Node node : nodes) {
            assertTrue(reached.contains(RoadFootprint.key(node.x(), node.z())),
                    style + " width " + width + ": route block (" + node.x() + ", " + node.z()
                            + ") can't be reached without jumping");
        }
    }

    @Test
    void oneWideDiagonalClimbIsWalkable() {
        // The road in Kyle's first screenshot: 1 wide, diagonal, climbing a block per block.
        List<int[]> xz = new ArrayList<>();
        int n = 20;
        int[] ground = new int[n];
        for (int i = 0; i < n; i++) {
            xz.add(new int[]{i, i});
            ground[i] = 64 + Math.max(0, Math.min(10, i - 4));
        }
        List<RoutePlan.Node> nodes = profiled(xz, ground);
        for (PathStyle style : PathStyle.values()) assertWalkable(style, 1, nodes);
    }

    @Test
    void steadyClimbIsWalkableInEveryStyleAndWidth() {
        // Kyle's third screenshot: a staircase climb; slabs alone left a jump on every step.
        List<int[]> xz = new ArrayList<>();
        int n = 24;
        int[] ground = new int[n];
        for (int i = 0; i < n; i++) {
            xz.add(new int[]{i, 0});
            ground[i] = 64 + Math.max(0, Math.min(8, i - 6));
        }
        List<RoutePlan.Node> nodes = profiled(xz, ground);
        for (PathStyle style : PathStyle.values()) {
            for (int width : PathWidths.OPTIONS) assertWalkable(style, width, nodes);
        }
    }

    @Test
    void windingRoadOverRollingGroundIsWalkable() {
        // Mixed straight and diagonal stretches, single rises, runs of rises and dips.
        List<int[]> xz = new ArrayList<>();
        int x = 0;
        int z = 0;
        for (int i = 0; i < 60; i++) {
            xz.add(new int[]{x, z});
            x++;
            if (i % 3 != 0) z += (i / 15) % 2 == 0 ? 1 : -1;
        }
        int[] ground = new int[xz.size()];
        for (int i = 0; i < ground.length; i++) ground[i] = 64 + (int) Math.round(5 * Math.sin(i / 6.0) + 2 * Math.sin(i / 2.3));
        List<RoutePlan.Node> nodes = profiled(xz, ground);
        for (PathStyle style : PathStyle.values()) {
            for (int width : PathWidths.OPTIONS) assertWalkable(style, width, nodes);
        }
    }

    @Test
    void flatRoadIsTriviallyWalkable() {
        List<RoutePlan.Node> nodes = new ArrayList<>();
        for (int i = 0; i < 10; i++) nodes.add(new RoutePlan.Node(i, i / 2, 64, 64, PATH, false));
        assertWalkable(PathStyle.COBBLE_ROAD, 1, nodes);
    }

    /**
     * Kyle, 2026-10-09: the top of a 5-wide road up a peak was a jumble. Every column of the
     * road — not just the route — must be reachable from the start without jumping, apart
     * from the high side of a drop the job rails off.
     */
    @Test
    void everyColumnOfAWideRoadUpAPeakIsWalkable() {
        TerrainView cone = (x, z) -> (Math.abs(x) > 120 || Math.abs(z) > 120) ? null
                : new TerrainColumn(120 - (int) Math.round(Math.hypot(x, z)), TerrainColumn.NO_WATER, false);
        for (PathClimb climb : PathClimb.values()) {
            for (int width : new int[]{3, 5}) {
                RoutePlanner.Outcome outcome = RoutePlanner.plan(
                        List.of(new GridAStar.Point(-50, -30), new GridAStar.Point(0, 0)), width, cone, climb);
                assertTrue(outcome.ok(), outcome.failure());
                List<RoutePlan.Node> nodes = outcome.plan().nodes();
                RoadFootprint fp = RoadFootprint.of(nodes, width);
                RoadSurface surface = new RoadSurface(PathStyle.COBBLE_ROAD, width, nodes, fp);
                Set<Long> reached = reach(surface, fp, nodes);
                int stranded = 0;
                for (RoadFootprint.Cell c : fp.cells()) {
                    if (!reached.contains(RoadFootprint.key(c.x(), c.z())) && !surface.dropRail(c)) stranded++;
                }
                assertEquals(0, stranded, climb + " width " + width + ": columns you'd have to jump to");
            }
        }
    }

    /** Kyle, 2026-10-09: the far side of a hill, a diagonal bridge stepping down, had steps you had to jump. */
    @Test
    void aBridgeSteppingDownADiagonalIsWalkableAcrossItsWidth() {
        List<RoutePlan.Node> nodes = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            boolean bridge = i >= 5 && i < 15;
            nodes.add(new RoutePlan.Node(i, i, bridge ? 50 : 80 - i, 80 - i, bridge ? HeightProfile.Kind.BRIDGE : PATH, false));
        }
        for (int width : new int[]{1, 3, 5}) {
            RoadFootprint fp = RoadFootprint.of(nodes, width);
            RoadSurface surface = new RoadSurface(PathStyle.TIMBER_BOARDWALK, width, nodes, fp);
            Set<Long> reached = reach(surface, fp, nodes);
            for (RoadFootprint.Cell c : fp.cells()) {
                assertTrue(reached.contains(RoadFootprint.key(c.x(), c.z())),
                        "width " + width + ": (" + c.x() + ", " + c.z() + ") needs a jump");
            }
            int deckStairs = 0;
            for (RoadFootprint.Cell c : fp.cells()) if (surface.isBridge(c) && surface.deckStair(c) != null) deckStairs++;
            assertTrue(deckStairs > 0, "the deck steps down with stairs");
        }
    }

    private static Set<Long> reach(RoadSurface surface, RoadFootprint fp, List<RoutePlan.Node> nodes) {
        RoadFootprint.Cell start = fp.at(nodes.getFirst().x(), nodes.getFirst().z());
        Set<Long> reached = new HashSet<>();
        ArrayDeque<RoadFootprint.Cell> queue = new ArrayDeque<>(List.of(start));
        while (!queue.isEmpty()) {
            RoadFootprint.Cell c = queue.poll();
            if (!reached.add(RoadFootprint.key(c.x(), c.z()))) continue;
            for (BlockFace dir : SIDES) {
                RoadFootprint.Cell n = fp.at(c.x() + dir.getModX(), c.z() + dir.getModZ());
                if (n == null) continue;
                if (surface(surface, n, dir, true) - surface(surface, c, dir, false) <= 0.5 + 1e-9) queue.add(n);
            }
        }
        return reached;
    }
}
