package com.houseofel.builder.pathfinder;

import java.util.List;

/**
 * A planned route: every centre-line block in order, and the numbers the Helper reads out.
 * Built by {@link RoutePlanner}; Phase 1 only previews it, Phase 2 will build from it.
 */
public record RoutePlan(List<Node> nodes, Stats stats) {

    /**
     * @param walkwayY the planned walkway block (the block a traveller stands on)
     * @param waypoint true at the start, every marked waypoint and the end
     */
    public record Node(int x, int z, int groundY, int walkwayY, HeightProfile.Kind kind, boolean waypoint) {
        public int cutFill() { return walkwayY - groundY; }
    }

    /**
     * @param length       blocks along the route (diagonal steps count as √2)
     * @param highestClimb largest height gained or lost in one continuous climb or descent
     * @param deepestCut   most blocks cut away under the walkway (PATH and STEPS blocks)
     * @param highestFill  most blocks filled under the walkway (PATH blocks; bridges don't fill)
     */
    public record Stats(double length, int bridges, double bridgeLength, int stepStretches,
                        int highestClimb, int deepestCut, int highestFill, int ladders, int ladderBlocks) {}

    /**
     * True when a ladder climbs between route block {@code i - 1} and {@code i}: the only
     * place the walkway changes by more than one block (Direct climb, see HeightProfile).
     */
    public static boolean ladderBefore(List<Node> nodes, int i) {
        return i > 0 && i < nodes.size() && Math.abs(nodes.get(i).walkwayY() - nodes.get(i - 1).walkwayY()) > 1;
    }

    /** The lower of the two route blocks around a ladder — the ladder stands in its column. */
    public static int ladderFoot(List<Node> nodes, int i) {
        return nodes.get(i).walkwayY() < nodes.get(i - 1).walkwayY() ? i : i - 1;
    }

    public static Stats measure(List<Node> nodes) {
        double length = 0;
        double bridgeLength = 0;
        int bridges = 0;
        int steps = 0;
        int deepestCut = 0;
        int highestFill = 0;
        int highestClimb = 0;
        int climbStart = 0;
        int climbDir = 0;
        int ladders = 0;
        int ladderBlocks = 0;
        HeightProfile.Kind previous = null;
        for (int i = 0; i < nodes.size(); i++) {
            Node node = nodes.get(i);
            double step = i == 0 ? 1.0 : stepLength(nodes.get(i - 1), node);
            length += i == 0 ? 0 : step;
            if (node.kind() == HeightProfile.Kind.BRIDGE) {
                bridgeLength += step;
                if (previous != HeightProfile.Kind.BRIDGE) bridges++;
            } else {
                deepestCut = Math.max(deepestCut, -node.cutFill());
                highestFill = Math.max(highestFill, node.cutFill());
            }
            if (node.kind() == HeightProfile.Kind.STEPS && previous != HeightProfile.Kind.STEPS) steps++;
            previous = node.kind();

            if (ladderBefore(nodes, i)) {
                ladders++;
                ladderBlocks += Math.abs(node.walkwayY() - nodes.get(i - 1).walkwayY());
            }
            if (i > 0) {
                int dir = Integer.signum(node.walkwayY() - nodes.get(i - 1).walkwayY());
                if (dir != 0 && dir != climbDir) {
                    climbDir = dir;
                    climbStart = nodes.get(i - 1).walkwayY();
                }
                if (climbDir != 0) highestClimb = Math.max(highestClimb, Math.abs(node.walkwayY() - climbStart));
            }
        }
        return new Stats(length, bridges, bridgeLength, steps, highestClimb, deepestCut, highestFill, ladders, ladderBlocks);
    }

    private static double stepLength(Node a, Node b) {
        return a.x() != b.x() && a.z() != b.z() ? Math.sqrt(2) : 1.0;
    }
}
