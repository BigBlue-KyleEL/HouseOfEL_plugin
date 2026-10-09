package com.houseofel.builder.pathfinder;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.houseofel.builder.pathfinder.HeightProfile.Kind.BRIDGE;
import static com.houseofel.builder.pathfinder.HeightProfile.Kind.PATH;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pass 1 start → end, pass 2 back end → start, pass 3 start → end again. */
class PassOrderTest {

    private static RoutePlan.Node node(int x, int z, int y, HeightProfile.Kind kind) {
        return new RoutePlan.Node(x, z, y, y, kind, false);
    }

    /** Road east along z = 0, with a bridge from x = 10 to x = 30. */
    private static List<RoutePlan.Node> riverCrossing() {
        List<RoutePlan.Node> nodes = new ArrayList<>();
        for (int x = 0; x <= 40; x++) {
            boolean bridge = x >= 10 && x <= 30;
            nodes.add(node(x, 0, bridge ? 66 : 64, bridge ? BRIDGE : PATH));
        }
        return nodes;
    }

    private static List<DeckLayout.Work> work(PathStyle style, List<RoutePlan.Node> nodes) {
        return new DeckLayout(style, 3, nodes, RoadFootprint.of(nodes, 3)).work();
    }

    private static List<Integer> visits(int pass, int size) {
        List<Integer> order = new ArrayList<>();
        for (int step = 0; step < size; step++) order.add(PassOrder.index(pass, step, size));
        return order;
    }

    // --- Direction -------------------------------------------------------------------------

    @Test
    void passTwoVisitsExactlyTheReverseOfPassOneAndPassThreeGoesForward() {
        int size = work(PathStyle.COBBLE_ROAD, riverCrossing()).size();
        List<Integer> one = visits(1, size);
        List<Integer> two = visits(2, size);
        List<Integer> three = visits(3, size);
        List<Integer> reversed = new ArrayList<>(one);
        java.util.Collections.reverse(reversed);
        assertEquals(reversed, two);
        assertEquals(one, three);
        assertEquals(0, (int) one.getFirst());
        assertEquals(size - 1, (int) two.getFirst(), "pass 2 starts where pass 1 finished");
        assertEquals(0, (int) three.getFirst(), "pass 3 starts where pass 2 finished");
    }

    @Test
    void indexIsItsOwnInverse() {
        for (int pass = 1; pass <= 3; pass++) {
            for (int i = 0; i < 17; i++) assertEquals(i, PassOrder.index(pass, PassOrder.index(pass, i, 17), 17));
        }
    }

    @Test
    void backwardsBridgeDeckGrowsFromTheFarShoreSoThereIsAlwaysDeckBehindTheHelper() {
        List<RoutePlan.Node> nodes = riverCrossing();
        List<DeckLayout.Work> cells = work(PathStyle.STONE_BRICK_AVENUE, nodes);
        int lastNode = Integer.MAX_VALUE;
        Set<Integer> decked = new HashSet<>();
        for (int step = 0; step < cells.size(); step++) {
            DeckLayout.Work cell = cells.get(PassOrder.index(2, step, cells.size()));
            assertTrue(cell.node() <= lastNode, "pass 2 never steps forward along the route");
            lastNode = cell.node();
            if (cell.kind() == DeckLayout.Kind.DECK && cell.node() < 30) {
                assertTrue(decked.contains(cell.node() + 1),
                        "deck at node " + cell.node() + " goes in after the one beyond it");
            }
            if (cell.kind() == DeckLayout.Kind.DECK) decked.add(cell.node());
        }
    }

    @Test
    void raisedBoardwalkRailColumnsComeBeforeTheirDeckGoingBackwardsAndNeitherDependsOnTheOther() {
        List<RoutePlan.Node> nodes = new ArrayList<>();
        for (int x = 0; x <= 20; x++) nodes.add(node(x, 0, 64, PATH));
        List<DeckLayout.Work> cells = work(PathStyle.TIMBER_BOARDWALK, nodes);
        // Rail and deck columns of one route block never share a column, so grading one
        // can't undo the other whichever comes first.
        Set<Long> deckColumns = new HashSet<>();
        Set<Long> railColumns = new HashSet<>();
        for (DeckLayout.Work w : cells) {
            (w.kind() == DeckLayout.Kind.RAIL ? railColumns : deckColumns).add(RoadFootprint.key(w.x(), w.z()));
        }
        deckColumns.retainAll(railColumns);
        assertTrue(deckColumns.isEmpty());
        // Going backwards the Helper starts at the far end of the boardwalk.
        DeckLayout.Work first = cells.get(PassOrder.index(2, 0, cells.size()));
        assertEquals(20, first.node());
    }

    // --- Resume ----------------------------------------------------------------------------

    @Test
    void aFreshSaveMidPassTwoResumesOnTheNextColumnGoingBackwards() {
        int size = 100;
        int step = PassOrder.resumeStep(PassOrder.LAYOUT, 2, 37, size);
        assertEquals(37, step);
        assertEquals(size - 1 - 37, PassOrder.index(2, step, size), "37 done from the end; the 38th from the end is next");
    }

    @Test
    void aPhase3SaveMidPassTwoRestartsPassTwoFromTheEnd() {
        int step = PassOrder.resumeStep(PassOrder.LAYOUT_PHASE3, 2, 37, 100);
        assertEquals(0, step);
        assertEquals(99, PassOrder.index(2, step, 100));
    }

    @Test
    void aPhase3SaveInPassOneOrThreeCarriesOnWhereItWas() {
        assertEquals(37, PassOrder.resumeStep(PassOrder.LAYOUT_PHASE3, 1, 37, 100));
        assertEquals(37, PassOrder.resumeStep(PassOrder.LAYOUT_PHASE3, 3, 37, 100));
        assertEquals(37, PassOrder.index(3, 37, 100));
    }

    @Test
    void aPhase2SaveRestartsItsPassAsBefore() {
        for (int pass = 1; pass <= 3; pass++) assertEquals(0, PassOrder.resumeStep(PassOrder.LAYOUT_PHASE2, pass, 37, 100));
    }

    @Test
    void aCursorPastTheEndIsClamped() {
        assertEquals(100, PassOrder.resumeStep(PassOrder.LAYOUT, 3, 140, 100));
    }

    // --- Ghost markers ---------------------------------------------------------------------

    private static Set<Integer> deckNodes() {
        Set<Integer> s = new HashSet<>();
        for (int n = 10; n <= 30; n++) s.add(n);
        return s;
    }

    @Test
    void nothingIsLaidDuringPassOne() {
        List<RoutePlan.Node> nodes = riverCrossing();
        List<DeckLayout.Work> cells = work(PathStyle.COBBLE_ROAD, nodes);
        assertTrue(PassOrder.laidNodes(nodes, cells, 1, cells.size() / 2).isEmpty());
    }

    @Test
    void midPassTwoOnlyTheDecksFromTheFarEndBackAreLaid() {
        List<RoutePlan.Node> nodes = riverCrossing();
        List<DeckLayout.Work> cells = work(PathStyle.COBBLE_ROAD, nodes);
        // Step just past the centre of deck node 20, counting from the end.
        int centre20 = -1;
        for (int i = 0; i < cells.size(); i++) {
            DeckLayout.Work w = cells.get(i);
            if (w.node() == 20 && PassOrder.isCentre(nodes, w)) centre20 = i;
        }
        int step = PassOrder.index(2, centre20, cells.size()) + 1;
        Set<Integer> expected = new HashSet<>();
        for (int n = 20; n <= 30; n++) expected.add(n);
        assertEquals(expected, PassOrder.laidNodes(nodes, cells, 2, step));
        assertEquals(Set.of(), PassOrder.laidNodes(nodes, cells, 2, 0));
        assertEquals(deckNodes(), PassOrder.laidNodes(nodes, cells, 2, cells.size()));
    }

    @Test
    void passThreeKeepsEveryDeckAndAddsRoadFromTheStart() {
        List<RoutePlan.Node> nodes = riverCrossing();
        List<DeckLayout.Work> cells = work(PathStyle.COBBLE_ROAD, nodes);
        assertEquals(deckNodes(), PassOrder.laidNodes(nodes, cells, 3, 0));
        int centre5 = -1;
        for (int i = 0; i < cells.size(); i++) {
            if (cells.get(i).node() == 5 && PassOrder.isCentre(nodes, cells.get(i))) centre5 = i;
        }
        Set<Integer> expected = deckNodes();
        for (int n = 0; n <= 5; n++) expected.add(n);
        assertEquals(expected, PassOrder.laidNodes(nodes, cells, 3, centre5 + 1));
        assertEquals(nodes.size(), PassOrder.laidNodes(nodes, cells, 3, cells.size()).size(), "all laid at the end");
    }

    // --- Progress --------------------------------------------------------------------------

    @Test
    void percentClimbsSteadilyThroughAllThreePasses() {
        int size = 90;
        assertEquals(0, PassOrder.percent(1, 0, size));
        assertEquals(33, PassOrder.percent(2, 0, size));
        assertEquals(50, PassOrder.percent(2, 45, size), "half-way back along pass 2");
        assertEquals(66, PassOrder.percent(3, 0, size));
        assertEquals(100, PassOrder.percent(3, size, size));
        int last = -1;
        for (int pass = 1; pass <= 3; pass++) {
            for (int step = 0; step <= size; step++) {
                int p = PassOrder.percent(pass, step, size);
                assertTrue(p >= last, "never goes down");
                last = p;
            }
        }
        assertEquals(100, PassOrder.percent(1, 0, 0), "an empty road is done");
    }
}
