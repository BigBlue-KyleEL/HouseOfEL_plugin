package com.houseofel.builder.pathfinder;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Which way each of the road job's three passes walks its work list (Kyle, 2026-10-09):
 * pass 1 (clear) start → end, pass 2 (grade, decks, pillars) back end → start from where
 * pass 1 finished, pass 3 (pave, railings) start → end again — so the Helper never has to
 * get back to the start between passes. Pure, unit-tested.
 *
 * <p>The job's cursor is a <b>step</b>: how many columns of the current pass are done,
 * 0 → size whichever way the pass runs. {@link #index} turns it into the work-list index.
 */
public final class PassOrder {

    /** Save-file layouts: what a saved cursor means. */
    public static final int LAYOUT_PHASE2 = 1;      // road columns only, every pass forward
    public static final int LAYOUT_PHASE3 = 2;      // road, deck and rail work, every pass forward
    public static final int LAYOUT_PASS2_BACK = 3;  // same work list; cursor is a step, pass 2 backwards
    public static final int LAYOUT_COLUMNS = 4;     // as 3, plus column-by-column walkway heights (RoadFootprint)
    public static final int LAYOUT_POLISH = 5;      // as 4, and the raised boardwalk gets column heights too
    public static final int LAYOUT_MATERIALS = 6;   // as 5, built from the player's materials, not conjured
    public static final int LAYOUT = LAYOUT_MATERIALS;

    private PassOrder() {}

    public static boolean backwards(int pass) {
        return pass == 2;
    }

    /** Work-list index of step {@code step} of {@code pass}. Its own inverse: step = index(pass, i, size). */
    public static int index(int pass, int step, int size) {
        return backwards(pass) ? size - 1 - step : step;
    }

    /** +1 or -1: which way along the route the pass moves. */
    public static int direction(int pass) {
        return backwards(pass) ? -1 : 1;
    }

    /**
     * Where a saved job carries on in its pass. A Phase 2 save restarts its pass (the work
     * list grew). A Phase 3 save's cursor was a forward index — right as a step for passes 1
     * and 3, but mid-pass-2 the columns it finished aren't a run from the end, so pass 2
     * restarts from the end: finished columns are no-ops and RoadToil stops double Toil.
     */
    public static int resumeStep(int layout, int pass, int savedCursor, int size) {
        if (layout <= LAYOUT_PHASE2) return 0;
        if (layout == LAYOUT_PHASE3 && backwards(pass)) return 0;
        return Math.clamp(savedCursor, 0, size);
    }

    /** Overall progress across the three passes, 0–100. */
    public static int percent(int pass, int step, int size) {
        if (size <= 0) return 100;
        long done = (long) (pass - 1) * size + Math.min(step, size);
        return (int) (done * 100 / (3L * size));
    }

    /** The route block's own column, where its ghost marker stands. */
    public static boolean isCentre(List<RoutePlan.Node> nodes, DeckLayout.Work cell) {
        RoutePlan.Node node = nodes.get(cell.node());
        return cell.kind() != DeckLayout.Kind.RAIL && cell.x() == node.x() && cell.z() == node.z();
    }

    /** Decks are laid in pass 2 (so they can be walked); road surface in pass 3. */
    public static int layingPass(DeckLayout.Work cell) {
        return cell.kind() == DeckLayout.Kind.DECK ? 2 : 3;
    }

    /** Route blocks whose walkway is already down at this point of the job (their ghosts are retired). */
    public static Set<Integer> laidNodes(List<RoutePlan.Node> nodes, List<DeckLayout.Work> cells, int pass, int step) {
        Set<Integer> laid = new HashSet<>();
        for (int i = 0; i < cells.size(); i++) {
            DeckLayout.Work cell = cells.get(i);
            if (!isCentre(nodes, cell)) continue;
            int lays = layingPass(cell);
            if (pass > lays || (pass == lays && index(lays, i, cells.size()) < step)) laid.add(cell.node());
        }
        return laid;
    }
}
