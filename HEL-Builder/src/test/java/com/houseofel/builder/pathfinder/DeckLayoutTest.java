package com.houseofel.builder.pathfinder;

import org.bukkit.Axis;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import static com.houseofel.builder.pathfinder.HeightProfile.Kind.BRIDGE;
import static com.houseofel.builder.pathfinder.HeightProfile.Kind.PATH;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Bridges and the raised boardwalk: rails, posts, pillars and edge rows. */
class DeckLayoutTest {

    private static RoutePlan.Node node(int x, int z, int y, HeightProfile.Kind kind) {
        return new RoutePlan.Node(x, z, y, y, kind, false);
    }

    /** Road east along z = 0 at 64, with a bridge at 66 from x = 10 to x = 30 inclusive. */
    private static List<RoutePlan.Node> riverCrossing() {
        List<RoutePlan.Node> nodes = new ArrayList<>();
        for (int x = 0; x <= 40; x++) {
            boolean bridge = x >= 10 && x <= 30;
            nodes.add(node(x, 0, bridge ? 66 : (x == 9 || x == 31 ? 65 : 64), bridge ? BRIDGE : PATH));
        }
        return nodes;
    }

    private static DeckLayout layout(PathStyle style, int width, List<RoutePlan.Node> nodes) {
        return new DeckLayout(style, width, nodes, RoadFootprint.of(nodes, width));
    }

    private static List<DeckLayout.Work> rails(DeckLayout layout) {
        return layout.work().stream().filter(w -> w.kind() == DeckLayout.Kind.RAIL).toList();
    }

    // --- Rails ---------------------------------------------------------------------------

    @Test
    void railsSitOneOutsideTheWalkableWidthOnBothSides() {
        DeckLayout layout = layout(PathStyle.COBBLE_ROAD, 3, riverCrossing());
        for (int x = 10; x <= 30; x++) {
            assertNotNull(layout.railAt(x, -2), "north rail at " + x);
            assertNotNull(layout.railAt(x, 2), "south rail at " + x);
            assertNull(layout.railAt(x, -1), "walkable");
            assertNull(layout.railAt(x, 3), "only one block outside");
        }
        assertTrue(layout.railAt(-5, 2) == null && layout.railAt(3, 2) == null, "no rails along plain road");
        assertTrue(layout.railAt(-5, -2) == null && layout.railAt(3, -2) == null);
    }

    @Test
    void deckColumnsAreTheBridgesOwnAndNothingElse() {
        DeckLayout layout = layout(PathStyle.STONE_BRICK_AVENUE, 3, riverCrossing());
        for (DeckLayout.Work w : layout.work()) {
            if (w.kind() == DeckLayout.Kind.DECK) assertTrue(layout.isBridge(w.node()));
            if (w.kind() == DeckLayout.Kind.ROAD) assertFalse(layout.decked(w.node()));
        }
        assertEquals(1, layout.bridgeCount());
        assertEquals(21.0, layout.bridgeLength(), 1e-9, "21 deck blocks, x = 10..30, measured like the planner's bridge length");
    }

    @Test
    void diagonalRailsAreUnbrokenSoNothingSlipsThroughACorner() {
        List<RoutePlan.Node> nodes = new ArrayList<>();
        for (int i = 0; i < 30; i++) nodes.add(node(i, i, 66, i >= 5 && i < 25 ? BRIDGE : PATH));
        DeckLayout layout = layout(PathStyle.GRAVEL_PATH, 3, nodes);
        List<DeckLayout.Work> left = rails(layout).stream().filter(DeckLayout.Work::left).toList();
        // Walk the left rail: every rail column must touch the next one side-on (4-connected).
        Set<Long> cells = left.stream().map(w -> RoadFootprint.key(w.x(), w.z())).collect(Collectors.toSet());
        Set<Long> reached = new HashSet<>();
        java.util.ArrayDeque<DeckLayout.Work> queue = new java.util.ArrayDeque<>(List.of(left.getFirst()));
        while (!queue.isEmpty()) {
            DeckLayout.Work w = queue.poll();
            if (!reached.add(RoadFootprint.key(w.x(), w.z()))) continue;
            for (BlockFace f : new BlockFace[]{BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST}) {
                DeckLayout.Work n = layout.railAt(w.x() + f.getModX(), w.z() + f.getModZ());
                if (n != null && n.left() && cells.contains(RoadFootprint.key(n.x(), n.z()))) queue.add(n);
            }
        }
        assertEquals(cells.size(), reached.size(), "one continuous 4-connected rail");
        // And it really is a rail, not a walkway: none of it is on the deck.
        RoadFootprint fp = RoadFootprint.of(nodes, 3);
        for (DeckLayout.Work w : left) assertNull(fp.at(w.x(), w.z()));
    }

    @Test
    void fencesJoinTheirRailNeighboursAtTheSameHeight() {
        DeckLayout layout = layout(PathStyle.DIRT_TRAIL, 3, riverCrossing());
        DeckLayout.Work mid = layout.railAt(21, 2);
        DeckLayout.Block fence = layout.railing(mid);
        if (mid.post()) return; // a post isn't a fence; covered elsewhere
        assertEquals(Material.OAK_FENCE, fence.material());
        assertEquals(Set.of(BlockFace.EAST, BlockFace.WEST), fence.connections(), "runs along the bridge");
    }

    // --- Posts and pillars -----------------------------------------------------------------

    @Test
    void postsEveryFourBlocksPlusBothEndsOnBothSides() {
        DeckLayout layout = layout(PathStyle.DIRT_TRAIL, 3, riverCrossing());
        assertEquals(List.of(10, 14, 18, 22, 26, 30), layout.postNodes());
        Set<String> posts = new TreeSet<>();
        for (DeckLayout.Work w : rails(layout)) if (w.post()) posts.add(w.x() + "," + w.z());
        Set<String> expected = new TreeSet<>();
        for (int x : List.of(10, 14, 18, 22, 26, 30)) {
            expected.add(x + ",-2");
            expected.add(x + ",2");
        }
        assertEquals(expected, posts, "aligned rail posts and pillars under both edges");
    }

    @Test
    void railPostIsTheStylesPostUprightLog() {
        DeckLayout layout = layout(PathStyle.GRAVEL_PATH, 3, riverCrossing());
        DeckLayout.Block post = layout.railing(layout.railAt(14, 2));
        assertEquals(Material.SPRUCE_LOG, post.material());
        assertEquals(Axis.Y, post.axis());
        DeckLayout.Block chiseled = layout(PathStyle.STONE_BRICK_AVENUE, 3, riverCrossing()).railing(
                layout(PathStyle.STONE_BRICK_AVENUE, 3, riverCrossing()).railAt(14, -2));
        assertEquals(Material.CHISELED_STONE_BRICKS, chiseled.material());
    }

    @Test
    void pillarRunsToTheBedAndSinksOneIntoIt() {
        DeckLayout layout = layout(PathStyle.DIRT_TRAIL, 3, riverCrossing());
        DeckLayout.Work post = layout.railAt(14, 2);
        // Deck at 66; water 60..63; riverbed at 59.
        List<DeckLayout.PillarBlock> pillar = layout.pillar(post, 59, 63, true);
        assertEquals(65, pillar.getFirst().y(), "starts just under the deck");
        assertEquals(59, pillar.getLast().y(), "sunk one into the bed");
        assertEquals(7, pillar.size());
        assertEquals(Material.MOSSY_COBBLESTONE, pillar.getLast().block().material(), "Dirt Trail footing");
        for (DeckLayout.PillarBlock p : pillar.subList(0, pillar.size() - 1)) {
            assertTrue(PathStyle.DIRT_TRAIL.bridge().pillar().contains(p.block().material()));
            assertEquals(Axis.Y, p.block().axis(), "logs stand upright");
        }
        assertEquals(6, layout.pillar(post, 59, 63, false).size(), "a built bed isn't sunk into");
    }

    @Test
    void tooDeepAPillarIsSkippedAndNoDropMeansNoPillar() {
        DeckLayout layout = layout(PathStyle.COBBLE_ROAD, 3, riverCrossing());
        DeckLayout.Work post = layout.railAt(18, -2);
        int deck = 66;
        assertFalse(layout.pillar(post, deck - 1 - DeckLayout.MAX_PILLAR_DEPTH, TerrainColumn.NO_WATER, true).isEmpty(),
                "exactly the limit is built");
        assertTrue(layout.pillar(post, deck - 2 - DeckLayout.MAX_PILLAR_DEPTH, TerrainColumn.NO_WATER, true).isEmpty(),
                "one deeper is skipped");
        assertTrue(layout.pillar(post, Integer.MIN_VALUE, TerrainColumn.NO_WATER, true).isEmpty(), "no bed found");
        assertTrue(layout.pillar(post, deck - 1, TerrainColumn.NO_WATER, true).isEmpty(), "ground right under the deck");
    }

    @Test
    void stonePillarsGetMossierAtTheWaterAndAChiseledCap() {
        DeckLayout layout = layout(PathStyle.STONE_BRICK_AVENUE, 3, riverCrossing());
        DeckLayout.Work post = layout.railAt(22, 2);
        List<DeckLayout.PillarBlock> pillar = layout.pillar(post, 55, 61, true);
        assertEquals(Material.CHISELED_STONE_BRICKS, pillar.getFirst().block().material(), "cap under the deck");
        Palette nearWater = PathStyle.STONE_BRICK_AVENUE.bridge().nearWater();
        Palette dry = PathStyle.STONE_BRICK_AVENUE.bridge().pillar();
        for (DeckLayout.PillarBlock p : pillar.subList(1, pillar.size())) {
            if (p.y() <= 61 + DeckLayout.NEAR_WATER_ABOVE) {
                assertTrue(nearWater.contains(p.block().material()), "near water at " + p.y());
            } else {
                assertTrue(dry.contains(p.block().material()), "dry above the water at " + p.y());
            }
        }
        long mossy = pillar.stream().filter(p -> p.block().material() == Material.MOSSY_STONE_BRICKS).count();
        assertTrue(mossy >= 2, "the wet part goes mossy: " + mossy);
    }

    @Test
    void dryRavinePillarsDontGoMossy() {
        DeckLayout layout = layout(PathStyle.COBBLE_ROAD, 3, riverCrossing());
        for (DeckLayout.PillarBlock p : layout.pillar(layout.railAt(26, 2), 50, TerrainColumn.NO_WATER, true)) {
            assertTrue(PathStyle.COBBLE_ROAD.bridge().pillar().contains(p.block().material()), "y " + p.y());
        }
    }

    // --- Edge rows -------------------------------------------------------------------------

    @Test
    void edgeRowsPerStyle() {
        List<RoutePlan.Node> nodes = riverCrossing();
        DeckLayout.Block dirt = layout(PathStyle.DIRT_TRAIL, 3, nodes).edge(layout(PathStyle.DIRT_TRAIL, 3, nodes).railAt(20, 2));
        assertEquals(Material.STRIPPED_OAK_LOG, dirt.material());
        assertEquals(Axis.X, dirt.axis(), "beam lies along the bridge");
        assertEquals(Material.STRIPPED_SPRUCE_LOG,
                layout(PathStyle.GRAVEL_PATH, 3, nodes).edge(layout(PathStyle.GRAVEL_PATH, 3, nodes).railAt(20, 2)).material());
        assertEquals(Material.STONE_BRICKS,
                layout(PathStyle.COBBLE_ROAD, 3, nodes).edge(layout(PathStyle.COBBLE_ROAD, 3, nodes).railAt(20, 2)).material());
        assertEquals(Material.POLISHED_ANDESITE,
                layout(PathStyle.STONE_BRICK_AVENUE, 3, nodes).edge(layout(PathStyle.STONE_BRICK_AVENUE, 3, nodes).railAt(20, 2)).material());
        DeckLayout.Block sand = layout(PathStyle.SANDSTONE_ROAD, 3, nodes).edge(layout(PathStyle.SANDSTONE_ROAD, 3, nodes).railAt(20, 2));
        assertEquals(Material.SMOOTH_SANDSTONE_SLAB, sand.material());
        assertTrue(sand.topSlab(), "an edge slab sits flush with the deck top, railing on it");
    }

    @Test
    void deckSlabsSitInTheTopHalf() {
        DeckLayout layout = layout(PathStyle.DIRT_TRAIL, 3, riverCrossing());
        int slabs = 0;
        for (DeckLayout.Work w : layout.work()) {
            if (w.kind() != DeckLayout.Kind.DECK) continue;
            DeckLayout.Block deck = layout.deck(w);
            assertTrue(PathStyle.DIRT_TRAIL.bridge().deck().contains(deck.material()));
            if (deck.material() == Material.OAK_SLAB) {
                slabs++;
                assertTrue(deck.topSlab(), "flush, not a hole in the deck");
            }
        }
        assertTrue(slabs > 0, "the mix includes some slabs");
    }

    // --- Raised boardwalk ------------------------------------------------------------------

    @Test
    void boardwalkIsAllDeckOneUpWithPostsAlongItsWholeLength() {
        List<RoutePlan.Node> nodes = new ArrayList<>();
        for (int x = 0; x <= 20; x++) nodes.add(node(x, 0, 64, PATH));
        DeckLayout layout = layout(PathStyle.TIMBER_BOARDWALK, 3, nodes);
        for (int i = 0; i <= 20; i++) {
            assertTrue(layout.decked(i));
            assertEquals(65, layout.deckY(i), "one block above the planned walkway");
        }
        assertEquals(List.of(0, 4, 8, 12, 16, 20), layout.postNodes(), "every 4 plus both ends");
        DeckLayout.Work post = layout.railAt(4, 2);
        assertTrue(post.post());
        // Graded ground at 63 under a 65 deck: the post fills the gap at 64 and sinks into 63.
        List<DeckLayout.PillarBlock> pillar = layout.pillar(post, 63, TerrainColumn.NO_WATER, true);
        assertEquals(List.of(64, 63), pillar.stream().map(DeckLayout.PillarBlock::y).toList());
        for (DeckLayout.PillarBlock p : pillar) assertEquals(Axis.Y, p.block().axis());
        assertEquals(Material.STRIPPED_SPRUCE_LOG, layout.edge(post).material(), "edge beam");
        assertEquals(0, layout.bridgeCount(), "a boardwalk on dry land isn't a bridge");
    }

    @Test
    void boardwalkEntranceIsntRailedShut() {
        List<RoutePlan.Node> nodes = new ArrayList<>();
        for (int x = 0; x <= 20; x++) nodes.add(node(x, 0, 64, PATH));
        DeckLayout layout = layout(PathStyle.TIMBER_BOARDWALK, 3, nodes);
        for (int z = -1; z <= 1; z++) {
            assertNull(layout.railAt(-1, z), "open at the start");
            assertNull(layout.railAt(21, z), "open at the end");
        }
        assertNotNull(layout.railAt(0, 2));
        assertNotNull(layout.railAt(20, -2));
    }

    @Test
    void groundLevelStylesOnlyDeckTheirBridges() {
        DeckLayout layout = layout(PathStyle.COBBLE_ROAD, 3, riverCrossing());
        assertFalse(layout.decked(5));
        assertTrue(layout.decked(15));
        assertEquals(64, layout.deckY(5));
        assertEquals(66, layout.deckY(15), "the deck is at the height the preview showed");
    }

    // --- Work order ------------------------------------------------------------------------

    @Test
    void workGoesStartToEndWithEachBlocksRailsRightAfterItsDeck() {
        DeckLayout layout = layout(PathStyle.DIRT_TRAIL, 3, riverCrossing());
        int lastNode = -1;
        for (DeckLayout.Work w : layout.work()) {
            assertTrue(w.node() >= lastNode, "never goes back along the route");
            lastNode = w.node();
        }
        // Every road column of the Phase 2 footprint is in the Phase 3 list, in the same order.
        List<RoadFootprint.Cell> road = RoadFootprint.of(riverCrossing(), 3).cells();
        List<String> fromWork = layout.work().stream().filter(w -> w.kind() != DeckLayout.Kind.RAIL)
                .map(w -> w.x() + "," + w.z()).toList();
        assertEquals(road.stream().map(c -> c.x() + "," + c.z()).toList(), fromWork);
    }

    @Test
    void boardwalkRailsFollowTheDeckAsItClimbs() {
        // A diagonal boardwalk climbing a block per route block: column heights vary across
        // the width, and every rail sits level with the highest deck beside it.
        List<RoutePlan.Node> nodes = new ArrayList<>();
        for (int i = 0; i < 20; i++) nodes.add(node(i, i, 64 + i / 2, PATH));
        RoadFootprint fp = RoadFootprint.of(nodes, 3);
        DeckLayout layout = layout(PathStyle.TIMBER_BOARDWALK, 3, nodes);
        for (DeckLayout.Work rail : rails(layout)) {
            int best = Integer.MIN_VALUE;
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                RoadFootprint.Cell n = fp.at(rail.x() + d[0], rail.z() + d[1]);
                if (n != null) best = Math.max(best, n.walkwayY() + DeckLayout.BOARDWALK_RAISE);
            }
            if (best != Integer.MIN_VALUE) assertEquals(best, layout.deckAt(rail.x(), rail.z()), "rail at " + rail);
        }
        for (RoadFootprint.Cell c : fp.cells()) {
            assertEquals(c.walkwayY() + 1, layout.deckAt(c.x(), c.z()), "deck one above each column's walkway");
        }
    }

    // --- Fewer pillars (Kyle, 2026-10-11) ---------------------------------------------------

    /** A V-shaped valley under x = 10..50, 34 deep in the middle. */
    private static int valley(int x) {
        if (x < 10 || x > 50) return 64;
        return (int) Math.round(64 - 34 * (1 - Math.abs(x - 30) / 20.0));
    }

    /** Road east along z = 0 at 64, bridging the valley from x = 10 to 50. */
    private static List<RoutePlan.Node> valleyBridge() {
        List<RoutePlan.Node> nodes = new ArrayList<>();
        for (int x = 0; x <= 60; x++) {
            boolean bridge = x >= 10 && x <= 50;
            nodes.add(new RoutePlan.Node(x, 0, valley(x), bridge ? 64 : valley(x), bridge ? BRIDGE : PATH, false));
        }
        return nodes;
    }

    /** A bridge 20 up: east 20, a tight U-turn, and back west 8 blocks over. */
    private static List<RoutePlan.Node> hairpin() {
        List<RoutePlan.Node> nodes = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        List<int[]> pts = new ArrayList<>();
        for (int x = 0; x <= 20; x++) pts.add(new int[]{x, 0});
        for (int a = -90; a <= 90; a += 5) {
            double t = Math.toRadians(a);
            pts.add(new int[]{20 + (int) Math.round(4 * Math.cos(t)), 4 + (int) Math.round(4 * Math.sin(t))});
        }
        for (int x = 20; x >= 0; x--) pts.add(new int[]{x, 8});
        for (int[] p : pts) {
            if (seen.add(p[0] + "," + p[1])) nodes.add(new RoutePlan.Node(p[0], p[1], 50, 70, BRIDGE, false));
        }
        return nodes;
    }

    @Test
    void tallValleyBridgeStandsOnAFewPillarsNotAForest() {
        DeckLayout layout = layout(PathStyle.DIRT_TRAIL, 3, valleyBridge());
        List<int[]> pillars = layout.pillarColumns();
        assertTrue(pillars.size() <= 5, "was 18 at a pair every 4; got " + pillars.size());
        for (int[] p : pillars) assertEquals(0, p[1], "one middle pillar under a 3-wide deck");
        // Along the deck the gaps grow with height: 12 apart where it's tall.
        List<Integer> xs = pillars.stream().map(p -> p[0]).sorted().toList();
        for (int i = 1; i < xs.size(); i++) {
            int gap = xs.get(i) - xs.get(i - 1);
            int h = 63 - valley(xs.get(i));
            assertTrue(gap >= Math.min(DeckLayout.pillarSpacing(h), DeckLayout.MIN_PILLAR_GAP), "gap " + gap + " at x=" + xs.get(i));
        }
    }

    @Test
    void wideDecksStandOnPairsUnderTheRails() {
        DeckLayout layout = layout(PathStyle.STONE_BRICK_AVENUE, 5, valleyBridge());
        List<int[]> pillars = layout.pillarColumns();
        assertFalse(pillars.isEmpty());
        for (int[] p : pillars) {
            assertNotNull(layout.railAt(p[0], p[1]), "under a rail column");
            assertTrue(layout.pillarAt(p[0], -p[1]), "with its partner on the other side");
        }
        assertTrue(pillars.size() <= 10, "was 18; got " + pillars.size());
    }

    @Test
    void noTwoPillarsCrowdTogetherOnAHairpin() {
        DeckLayout layout = layout(PathStyle.DIRT_TRAIL, 3, hairpin());
        List<int[]> pillars = layout.pillarColumns();
        assertTrue(pillars.size() < 28, "was 28 at a pair every 4; got " + pillars.size());
        for (int i = 0; i < pillars.size(); i++) {
            for (int j = i + 1; j < pillars.size(); j++) {
                double d = Math.hypot(pillars.get(i)[0] - pillars.get(j)[0], pillars.get(i)[1] - pillars.get(j)[1]);
                assertTrue(d >= DeckLayout.MIN_PILLAR_GAP, "pillars " + i + " and " + j + " only " + d + " apart");
            }
        }
    }

    @Test
    void aShortBridgeIsStillHeldUpAtBothEnds() {
        // Bridge x = 10..18 at 66 over a bed at 59.
        List<RoutePlan.Node> nodes = new ArrayList<>();
        for (int x = 0; x <= 27; x++) {
            boolean bridge = x >= 10 && x <= 18;
            nodes.add(new RoutePlan.Node(x, 0, bridge ? 59 : 64, bridge ? 66 : 64, bridge ? BRIDGE : PATH, false));
        }
        DeckLayout layout = layout(PathStyle.DIRT_TRAIL, 3, nodes);
        assertTrue(layout.pillarAt(10, 0), "start");
        assertTrue(layout.pillarAt(18, 0), "end");
        assertTrue(layout.pillarAt(14, 0), "every 4 when short (6 tall)");
    }

    @Test
    void aDeckOnTheGroundGetsNoPillars() {
        assertTrue(layout(PathStyle.DIRT_TRAIL, 3, riverCrossing()).pillarColumns().isEmpty(),
                "the test crossing's ground is level with its deck");
    }

    @Test
    void bracesHugThePillarTopAlongTheRoute() {
        DeckLayout layout = layout(PathStyle.DIRT_TRAIL, 3, valleyBridge());
        int[] p = layout.pillarColumns().get(1);
        List<DeckLayout.Brace> braces = layout.braces(p[0], p[1]);
        assertEquals(2, braces.size());
        for (DeckLayout.Brace b : braces) {
            assertEquals(p[1], b.z());
            assertEquals(1, Math.abs(b.x() - p[0]));
            assertEquals(b.x() < p[0] ? BlockFace.EAST : BlockFace.WEST, b.facing(), "back to the pillar");
            assertTrue(layout.brace(b, 62, PathStyle.DIRT_TRAIL.road()).name().endsWith("_STAIRS"));
        }
        assertTrue(layout.braces(p[0], p[1] + 5).isEmpty(), "no pillar, no braces");
    }
}
