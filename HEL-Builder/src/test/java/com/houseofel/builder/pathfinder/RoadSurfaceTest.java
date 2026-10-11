package com.houseofel.builder.pathfinder;

import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.houseofel.builder.pathfinder.HeightProfile.Kind.BRIDGE;
import static com.houseofel.builder.pathfinder.HeightProfile.Kind.PATH;
import static com.houseofel.builder.pathfinder.HeightProfile.Kind.STEPS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Footprint, accents and stair/slab shaping — what Pass 3 lays where. */
class RoadSurfaceTest {

    private static RoutePlan.Node node(int x, int z, int y, HeightProfile.Kind kind) {
        return new RoutePlan.Node(x, z, y, y, kind, false);
    }

    /** A straight road east along z = 0, flat at 64. */
    private static List<RoutePlan.Node> straight(int length) {
        List<RoutePlan.Node> nodes = new ArrayList<>();
        for (int x = 0; x < length; x++) nodes.add(node(x, 0, 64, PATH));
        return nodes;
    }

    // --- Footprint ----------------------------------------------------------------------

    @Test
    void straightRoadIsExactlyItsWidth() {
        RoadFootprint fp = RoadFootprint.of(straight(20), 5);
        for (int x = 2; x < 18; x++) {
            for (int z = -2; z <= 2; z++) assertNotNull(fp.at(x, z), "column " + x + "," + z);
            assertNull(fp.at(x, 3));
            assertNull(fp.at(x, -3));
        }
        assertTrue(fp.at(10, 2).edge());
        assertTrue(fp.at(10, -2).edge());
        assertFalse(fp.at(10, 1).edge());
    }

    @Test
    void leftAndRightAreSeenLookingAlongTheRoad() {
        // Travelling east, north (-z) is on the left.
        RoadFootprint fp = RoadFootprint.of(straight(10), 3);
        assertTrue(fp.at(5, -1).left());
        assertFalse(fp.at(5, 1).left());
    }

    @Test
    void diagonalRoadHasNoHoles() {
        List<RoutePlan.Node> nodes = new ArrayList<>();
        for (int i = 0; i < 20; i++) nodes.add(node(i, i, 64, PATH));
        RoadFootprint fp = RoadFootprint.of(nodes, 3);
        // Every column within 1.5 of the diagonal line is road — no checkerboard.
        for (int x = 2; x < 18; x++) {
            for (int z = 2; z < 18; z++) {
                double toLine = Math.abs(x - z) / Math.sqrt(2);
                if (toLine <= 1.0) assertNotNull(fp.at(x, z), "hole at " + x + "," + z);
                if (toLine > 2.2) assertNull(fp.at(x, z), "too wide at " + x + "," + z);
            }
        }
    }

    @Test
    void cellsAreOrderedStartToEndAndEachColumnAppearsOnce() {
        RoadFootprint fp = RoadFootprint.of(straight(15), 7);
        Set<Long> seen = new HashSet<>();
        int lastNode = -1;
        for (RoadFootprint.Cell cell : fp.cells()) {
            assertTrue(seen.add(RoadFootprint.key(cell.x(), cell.z())));
            assertTrue(cell.node() >= lastNode, "worked start to end");
            lastNode = cell.node();
        }
        assertEquals(15 * 7, fp.cells().size());
    }

    // --- Accents -------------------------------------------------------------------------

    @Test
    void stoneBrickAvenueGetsAKerbAndAChiseledPostEveryEightBlocksAlongTheRoute() {
        List<RoutePlan.Node> nodes = straight(40);
        RoadFootprint fp = RoadFootprint.of(nodes, 3);
        RoadSurface surface = new RoadSurface(PathStyle.STONE_BRICK_AVENUE, 3, nodes, fp);
        List<Integer> posts = new ArrayList<>();
        for (int x = 0; x < 40; x++) {
            Material left = surface.at(fp.at(x, -1)).walkway();
            Material right = surface.at(fp.at(x, 1)).walkway();
            assertEquals(left, right, "both edges match at " + x);
            if (left == Material.CHISELED_STONE_BRICKS) posts.add(x);
            else assertEquals(Material.POLISHED_ANDESITE, left, "kerb at " + x);
            assertTrue(PathStyle.STONE_BRICK_AVENUE.road().surface().contains(surface.at(fp.at(x, 0)).walkway()));
        }
        assertEquals(List.of(8, 16, 24, 32), posts);
    }

    @Test
    void surfaceLogsLieAlongTheRoadBarkUp() {
        // Sandstone Road mixes in stripped birch logs (Kyle, 2026-10-09): along X going east, along Z going south.
        for (boolean east : new boolean[]{true, false}) {
            List<RoutePlan.Node> nodes = new ArrayList<>();
            for (int i = 0; i < 200; i++) nodes.add(east ? node(i, 0, 64, PATH) : node(0, i, 64, PATH));
            RoadFootprint fp = RoadFootprint.of(nodes, 1);
            RoadSurface surface = new RoadSurface(PathStyle.SANDSTONE_ROAD, 1, nodes, fp);
            int logs = 0;
            for (RoadFootprint.Cell cell : fp.cells()) {
                RoadSurface.Placement p = surface.at(cell);
                if (p.walkway() == Material.STRIPPED_BIRCH_LOG) {
                    logs++;
                    assertEquals(east ? org.bukkit.Axis.X : org.bukkit.Axis.Z, p.beamAxis());
                } else if (p.stairFacing() == null) {
                    assertNull(p.beamAxis(), "only logs get an axis");
                }
            }
            assertTrue(logs > 0, "the mix does include logs");
        }
    }

    @Test
    void accentSpacingIsMeasuredAlongTheRouteNotWorldCoordinates() {
        // The same road shifted 3 blocks east keeps its posts 8 blocks from its own start.
        List<RoutePlan.Node> nodes = new ArrayList<>();
        for (int x = 3; x < 43; x++) nodes.add(node(x, 0, 64, PATH));
        RoadFootprint fp = RoadFootprint.of(nodes, 3);
        RoadSurface surface = new RoadSurface(PathStyle.SANDSTONE_ROAD, 3, nodes, fp);
        List<Integer> posts = new ArrayList<>();
        for (int x = 3; x < 43; x++) {
            if (surface.at(fp.at(x, 1)).walkway() == Material.CHISELED_SANDSTONE) posts.add(x);
        }
        assertEquals(List.of(11, 19, 27, 35), posts);
    }

    @Test
    void diagonalSpacingCountsDiagonalStepsAsLonger() {
        List<RoutePlan.Node> nodes = new ArrayList<>();
        for (int i = 0; i < 30; i++) nodes.add(node(i, i, 64, PATH));
        RoadFootprint fp = RoadFootprint.of(nodes, 3);
        RoadSurface surface = new RoadSurface(PathStyle.GRAVEL_PATH, 3, nodes, fp);
        Set<Integer> accentNodes = new java.util.TreeSet<>();
        for (RoadFootprint.Cell cell : fp.cells()) {
            if (surface.at(cell).walkway() == Material.COBBLESTONE) accentNodes.add(cell.node());
        }
        // Every 4 blocks along a diagonal is every 4/√2 ≈ 2.83 route blocks.
        Set<Integer> expected = new java.util.TreeSet<>();
        for (int i = 1; i < 30; i++) {
            if (Math.floor(i * Math.sqrt(2) / 4) != Math.floor((i - 1) * Math.sqrt(2) / 4)) expected.add(i);
        }
        assertEquals(expected, accentNodes);
        assertTrue(accentNodes.size() >= 9, "about one per 2.8 route blocks, not one per 4");
    }

    @Test
    void dirtTrailEdgeStonesAlternateSides() {
        List<RoutePlan.Node> nodes = straight(40);
        RoadFootprint fp = RoadFootprint.of(nodes, 3);
        RoadSurface surface = new RoadSurface(PathStyle.DIRT_TRAIL, 3, nodes, fp);
        List<String> stones = new ArrayList<>();
        for (int x = 0; x < 40; x++) {
            if (surface.at(fp.at(x, -1)).walkway() == Material.MOSSY_COBBLESTONE) stones.add("L" + x);
            if (surface.at(fp.at(x, 1)).walkway() == Material.MOSSY_COBBLESTONE) stones.add("R" + x);
        }
        assertEquals(List.of("R7", "L14", "R21", "L28", "R35"), stones);
    }

    @Test
    void oneWideRoadsGetNoKerbOrAccents() {
        List<RoutePlan.Node> nodes = straight(40);
        RoadFootprint fp = RoadFootprint.of(nodes, 1);
        RoadSurface surface = new RoadSurface(PathStyle.STONE_BRICK_AVENUE, 1, nodes, fp);
        for (int x = 0; x < 40; x++) {
            Material m = surface.at(fp.at(x, 0)).walkway();
            assertTrue(PathStyle.STONE_BRICK_AVENUE.road().surface().contains(m), "plain surface at " + x + ": " + m);
        }
    }

    @Test
    void groundLevelBeamKerbsLieAlongTheRoad() {
        // A kerb that's a log (only the Boardwalk has one) lies along the road. The Boardwalk
        // is raised in Phase 3, which moves its beams out to the rail row — see DeckLayoutTest.
        List<RoutePlan.Node> nodes = straight(10);
        RoadFootprint fp = RoadFootprint.of(nodes, 3);
        RoadSurface.Placement edge = new RoadSurface(PathStyle.TIMBER_BOARDWALK, 3, nodes, fp).at(fp.at(5, 1));
        assertTrue(PathStyle.TIMBER_BOARDWALK.road().surface().contains(edge.walkway()),
                "raised boardwalk: plain planks to the edge, beams on the rail row");
        assertNull(edge.beamAxis());
    }

    @Test
    void raisedBoardwalkSitsOneUpAndStepsDownAtBothEnds() {
        List<RoutePlan.Node> nodes = straight(10);
        RoadFootprint fp = RoadFootprint.of(nodes, 3);
        RoadSurface surface = new RoadSurface(PathStyle.TIMBER_BOARDWALK, 3, nodes, fp);
        assertEquals(65, surface.height(fp.at(5, 0)), "one above the planned walkway");
        assertEquals(BlockFace.EAST, surface.at(fp.at(0, 0)).stairFacing(), "start: climb on going east");
        assertEquals(BlockFace.WEST, surface.at(fp.at(9, 0)).stairFacing(), "end: climb on coming back");
        assertTrue(surface.isBoardwalkEnd(fp.at(0, 1)));
        assertFalse(surface.isBoardwalkEnd(fp.at(5, 0)));
        assertNull(surface.at(fp.at(5, 0)).stairFacing());
        assertNull(new RoadSurface(PathStyle.COBBLE_ROAD, 3, nodes, fp).at(fp.at(0, 0)).stairFacing(),
                "ground-level styles have no end stairs");
    }

    // --- Stairs and slabs ------------------------------------------------------------------

    /** Flat at 64 for 5 blocks, then a staircase up 1 per block, then flat at 69. */
    private static List<RoutePlan.Node> stairway(int dx, int dz) {
        List<RoutePlan.Node> nodes = new ArrayList<>();
        int y = 64;
        for (int i = 0; i < 15; i++) {
            if (i >= 5 && i < 10) y++;
            HeightProfile.Kind kind = (i >= 4 && i <= 10) ? STEPS : PATH;
            nodes.add(node(i * dx, i * dz, y, kind));
        }
        return nodes;
    }

    @Test
    void stairsFaceUphillOnAStraightClimb() {
        List<RoutePlan.Node> nodes = stairway(1, 0);
        RoadFootprint fp = RoadFootprint.of(nodes, 3);
        RoadSurface surface = new RoadSurface(PathStyle.COBBLE_ROAD, 3, nodes, fp);
        for (int x = 5; x < 10; x++) {
            for (int z = -1; z <= 1; z++) {
                RoadSurface.Placement p = surface.at(fp.at(x, z));
                assertEquals(BlockFace.EAST, p.stairFacing(), "climbing east at " + x + "," + z);
                assertTrue(p.walkway().name().endsWith("_STAIRS"));
            }
        }
        assertNull(surface.at(fp.at(3, 0)).stairFacing(), "flat before the climb");
        assertNull(surface.at(fp.at(12, 0)).stairFacing(), "flat after it");
    }

    @Test
    void stairsFaceUphillWhenTheRoadGoesDownToo() {
        // The same staircase walked the other way: travelling west, going down.
        List<RoutePlan.Node> nodes = new ArrayList<>(stairway(1, 0));
        java.util.Collections.reverse(nodes);
        RoadFootprint fp = RoadFootprint.of(nodes, 1);
        RoadSurface surface = new RoadSurface(PathStyle.STONE_BRICK_AVENUE, 1, nodes, fp);
        for (int x = 5; x < 10; x++) assertEquals(BlockFace.EAST, surface.at(fp.at(x, 0)).stairFacing());
    }

    @Test
    void diagonalStairsAlwaysFaceARealStep() {
        List<RoutePlan.Node> nodes = stairway(1, 1);
        RoadFootprint fp = RoadFootprint.of(nodes, 3);
        RoadSurface surface = new RoadSurface(PathStyle.COBBLE_ROAD, 3, nodes, fp);
        int stairsFound = 0;
        for (RoadFootprint.Cell cell : fp.cells()) {
            RoadSurface.Placement p = surface.at(cell);
            if (p.stairFacing() == null) continue;
            stairsFound++;
            BlockFace face = p.stairFacing();
            // The block in front (opposite the facing) must be exactly one lower.
            RoadFootprint.Cell front = fp.at(cell.x() - face.getModX(), cell.z() - face.getModZ());
            assertNotNull(front, "a stair's front is road at " + cell);
            assertEquals(surface.height(cell) - 1, surface.height(front), "front is one lower at " + cell);
            assertTrue(face == BlockFace.EAST || face == BlockFace.SOUTH, "faces uphill (+x/+z): " + face);
        }
        assertTrue(stairsFound >= 10, "the diagonal climb is a staircase: " + stairsFound);
    }

    @Test
    void singleRiseIsAStairNotASlab() {
        // Kyle, 2026-10-09: mixed slabs and stairs looked messy — every rise is a stair now.
        List<RoutePlan.Node> nodes = new ArrayList<>();
        for (int x = 0; x < 10; x++) nodes.add(node(x, 0, x < 5 ? 64 : 65, PATH));
        RoadFootprint fp = RoadFootprint.of(nodes, 1);
        RoadSurface surface = new RoadSurface(PathStyle.COBBLE_ROAD, 1, nodes, fp);
        assertEquals(BlockFace.EAST, surface.at(fp.at(5, 0)).stairFacing(), "the rise is a stair facing up it");
        assertNull(surface.at(fp.at(4, 0)).slabAbove(), "no slab in front of a stair's low side");
        assertNull(surface.at(fp.at(3, 0)).slabAbove());
    }

    @Test
    void halfStepOnlyBesideAStairsSideOrBack() {
        // A wide road whose middle steps up: the side columns meet the stair row from the side.
        List<RoutePlan.Node> nodes = new ArrayList<>();
        for (int x = 0; x < 10; x++) nodes.add(node(x, 0, x < 5 ? 64 : 65, PATH));
        RoadFootprint fp = RoadFootprint.of(nodes, 3);
        RoadSurface surface = new RoadSurface(PathStyle.COBBLE_ROAD, 3, nodes, fp);
        for (int z = -1; z <= 1; z++) {
            assertEquals(BlockFace.EAST, surface.at(fp.at(5, z)).stairFacing(), "a whole row of stairs at z " + z);
            assertNull(surface.at(fp.at(4, z)).slabAbove(), "no slabs in front of them at z " + z);
        }
    }

    @Test
    void everyStyleClimbsAStaircaseWithStairsNotSlabs() {
        // Kyle, 2026-10-09: slabs on every step of a climb still left a jump on each one.
        List<RoutePlan.Node> nodes = stairway(1, 0);
        RoadFootprint fp = RoadFootprint.of(nodes, 1);
        for (PathStyle style : PathStyle.values()) {
            RoadSurface surface = new RoadSurface(style, 1, nodes, fp);
            for (int x = 5; x < 10; x++) {
                RoadSurface.Placement p = surface.at(fp.at(x, 0));
                assertEquals(BlockFace.EAST, p.stairFacing(), style + " stair at " + x);
                assertNull(p.slabAbove(), style + ": no slab on a staircase at " + x);
            }
        }
        assertEquals(Material.OAK_STAIRS, new RoadSurface(PathStyle.DIRT_TRAIL, 1, nodes, fp).at(fp.at(6, 0)).walkway());
    }

    @Test
    void dirtTrailHalfStepSitsOnCoarseDirtSoThePathDoesntRevert() {
        // Beside a one-block ridge (never a stair), so the road gets the half-step up to it.
        List<RoutePlan.Node> nodes = new ArrayList<>();
        int[] heights = {64, 64, 64, 64, 64, 65, 64, 64};
        for (int x = 0; x < heights.length; x++) nodes.add(node(x, 0, heights[x], PATH));
        RoadFootprint fp = RoadFootprint.of(nodes, 1, false);
        RoadSurface.Placement p = new RoadSurface(PathStyle.DIRT_TRAIL, 1, nodes, fp).at(fp.at(4, 0));
        assertEquals(Material.OAK_SLAB, p.slabAbove(), "the oak half-step up to the ridge");
        assertNotEquals(Material.DIRT_PATH, p.walkway(), "no dirt path under a slab (it would revert)");
    }

    @Test
    void bridgeColumnsTakeTheirDeckFromDeckLayout() {
        List<RoutePlan.Node> nodes = new ArrayList<>(straight(10));
        nodes.set(5, node(5, 0, 64, BRIDGE));
        RoadFootprint fp = RoadFootprint.of(nodes, 1);
        RoadSurface surface = new RoadSurface(PathStyle.COBBLE_ROAD, 1, nodes, fp);
        assertNull(surface.at(fp.at(5, 0)), "the deck block comes from DeckLayout");
        assertTrue(surface.isBridge(fp.at(5, 0)));
        assertFalse(surface.isBridge(fp.at(4, 0)));
    }

    @Test
    void bridgeAndRoadJoinWithAHalfStepNeverAStepUp() {
        // Road at 64 up to a bridge deck at 65, then back down to road at 64.
        List<RoutePlan.Node> nodes = new ArrayList<>();
        for (int x = 0; x < 15; x++) nodes.add(node(x, 0, x >= 5 && x < 10 ? 65 : 64, x >= 5 && x < 10 ? BRIDGE : PATH));
        RoadFootprint fp = RoadFootprint.of(nodes, 1);
        RoadSurface surface = new RoadSurface(PathStyle.COBBLE_ROAD, 1, nodes, fp);
        // The deck end one above the road is a stair facing up onto the deck, so no half-step.
        assertEquals(BlockFace.EAST, surface.deckStair(fp.at(5, 0)).stairFacing(), "a stair up onto the deck");
        assertEquals(BlockFace.WEST, surface.deckStair(fp.at(9, 0)).stairFacing(), "and at the far end");
        assertNull(surface.slabAbove(fp.at(4, 0)));
        assertNull(surface.slabAbove(fp.at(7, 0)), "level along the deck");
        for (int x = 1; x < 15; x++) {
            assertTrue(Math.abs(surface.height(fp.at(x, 0)) - surface.height(fp.at(x - 1, 0))) <= 1,
                    "never more than one block between deck and road at " + x);
        }
    }

    @Test
    void deckEndBelowTheRoadGetsTheHalfStep() {
        List<RoutePlan.Node> nodes = new ArrayList<>();
        for (int x = 0; x < 10; x++) nodes.add(node(x, 0, x < 5 ? 64 : 63, x < 5 ? PATH : BRIDGE));
        RoadFootprint fp = RoadFootprint.of(nodes, 1);
        RoadSurface surface = new RoadSurface(PathStyle.STONE_BRICK_AVENUE, 1, nodes, fp);
        assertEquals(BlockFace.WEST, surface.at(fp.at(4, 0)).stairFacing(), "the road steps down onto the deck by a stair");
        assertNull(surface.slabAbove(fp.at(5, 0)), "walking up from the deck meets the stair's low side");
        assertNull(surface.slabAbove(fp.at(4, 0)));
    }
}
