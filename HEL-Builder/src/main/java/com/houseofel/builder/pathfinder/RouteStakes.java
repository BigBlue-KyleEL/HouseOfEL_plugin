package com.houseofel.builder.pathfinder;

import com.houseofel.builder.stakeout.StakeOutPreview;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;

/**
 * The Stake-Out markers for a planned route, shared by the Phase 1 preview and the running
 * road job (which keeps them up and retires each one as the road replaces it). Every stake
 * is grouped by its route block index, so a job can retire them block by block. Pure.
 */
public final class RouteStakes {

    private RouteStakes() {}

    /**
     * One marker per route block down the centre line; {@code yOf} gives each block's marker
     * height. A ladder (Direct climb) also gets a column of step markers up its face, in the
     * foot block's group so it retires with that block.
     */
    public static List<StakeOutPreview.Stake> line(List<RoutePlan.Node> nodes, IntUnaryOperator yOf) {
        List<StakeOutPreview.Stake> line = new ArrayList<>(nodes.size());
        for (int i = 0; i < nodes.size(); i++) {
            RoutePlan.Node node = nodes.get(i);
            StakeOutPreview.Label label = node.waypoint() ? StakeOutPreview.Label.POINT : labelOf(node.kind());
            line.add(new StakeOutPreview.Stake(node.x() + 0.5, yOf.applyAsInt(i), node.z() + 0.5, label, i));
            if (RoutePlan.ladderBefore(nodes, i)) {
                int foot = RoutePlan.ladderFoot(nodes, i);
                int top = foot == i ? i - 1 : i;
                RoutePlan.Node f = nodes.get(foot);
                for (int y = yOf.applyAsInt(foot) + 1; y < yOf.applyAsInt(top); y++) {
                    line.add(new StakeOutPreview.Stake(f.x() + 0.5, y, f.z() + 0.5, StakeOutPreview.Label.STEP, foot));
                }
            }
        }
        return line;
    }

    /** Both road edges, for the outline look. */
    public static List<StakeOutPreview.Stake> outline(List<RoutePlan.Node> nodes, int width, IntUnaryOperator yOf) {
        List<StakeOutPreview.Stake> outline = new ArrayList<>();
        for (RouteGeometry.Edge edge : RouteGeometry.edges(nodes, width)) {
            int i = edge.nodeIndex();
            outline.add(new StakeOutPreview.Stake(edge.x(), yOf.applyAsInt(i), edge.z(), labelOf(nodes.get(i).kind()), i));
        }
        return outline;
    }

    public static StakeOutPreview.Label labelOf(HeightProfile.Kind kind) {
        return switch (kind) {
            case PATH -> StakeOutPreview.Label.LINE;
            case STEPS -> StakeOutPreview.Label.STEP;
            case BRIDGE -> StakeOutPreview.Label.BRIDGE;
        };
    }
}
