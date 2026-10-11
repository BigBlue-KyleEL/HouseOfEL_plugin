package com.houseofel.builder.pathfinder;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Plans a whole route: A* for each consecutive waypoint pair ({@link GridAStar}), joined
 * into one centre line, then a height profile over it ({@link HeightProfile}). Pure — it
 * only reads a {@link TerrainView}, so the service runs it on an async thread.
 */
public final class RoutePlanner {

    /** Longest route in one job, measured as the straight-line sum between waypoints. */
    public static final int MAX_ROUTE_LENGTH = 1_000;
    /** Expansions allowed per leg before the search gives up. */
    public static final int NODE_CAP = 400_000;

    /** Either a plan or a refusal the Helper can read out as-is. */
    public record Outcome(RoutePlan plan, String failure) {
        public boolean ok() { return plan != null; }
    }

    private RoutePlanner() {}

    /**
     * How far either side of the straight line a leg may wander. A quarter of the leg —
     * enough to wind round a hill or a lake — but at least 16 so short legs can still
     * dodge a house, and at most 40 so a long leg doesn't load a huge strip of chunks.
     */
    public static int corridorFor(double legLength) {
        return (int) Math.clamp(Math.round(legLength / 4), 16, 40);
    }

    public static Outcome plan(List<GridAStar.Point> waypoints, int width, TerrainView terrain) {
        return plan(waypoints, width, terrain, HeightProfile.Rules.DEFAULT, NODE_CAP);
    }

    /** The wizard's way in: search costs and ladder rules come from the climb. */
    public static Outcome plan(List<GridAStar.Point> waypoints, int width, TerrainView terrain, PathClimb climb) {
        return plan(waypoints, width, terrain, climb, null);
    }

    /**
     * @param airHeights per waypoint, the walkway height of an air point (Phase B: clicked in
     *                   the air with the rod, the road must reach exactly there), or null for
     *                   a point on the ground; the list itself may be null
     */
    public static Outcome plan(List<GridAStar.Point> waypoints, int width, TerrainView terrain, PathClimb climb,
                               List<Integer> airHeights) {
        return plan(waypoints, width, terrain, climb.rules(), NODE_CAP, climb.costs(), airHeights);
    }

    public static Outcome plan(List<GridAStar.Point> waypoints, int width, TerrainView terrain,
                               HeightProfile.Rules rules, int nodeCap) {
        return plan(waypoints, width, terrain, rules, nodeCap, GridAStar.Costs.LEGACY);
    }

    public static Outcome plan(List<GridAStar.Point> waypoints, int width, TerrainView terrain,
                               HeightProfile.Rules rules, int nodeCap, GridAStar.Costs costs) {
        return plan(waypoints, width, terrain, rules, nodeCap, costs, null);
    }

    public static Outcome plan(List<GridAStar.Point> waypoints, int width, TerrainView terrain,
                               HeightProfile.Rules rules, int nodeCap, GridAStar.Costs costs, List<Integer> airHeights) {
        if (waypoints.size() < 2) return new Outcome(null, "I need a start and an end point.");
        int halfWidth = PathWidths.halfWidth(width);

        List<GridAStar.Point> line = new ArrayList<>();
        int[] waypointAt = new int[waypoints.size()];
        for (int leg = 0; leg + 1 < waypoints.size(); leg++) {
            GridAStar.Point from = waypoints.get(leg);
            GridAStar.Point to = waypoints.get(leg + 1);
            int corridor = corridorFor(RouteGeometry.distance(from, to));
            GridAStar.Result result = GridAStar.find(terrain, from, to, halfWidth, corridor, nodeCap, costs);
            if (!result.found()) return new Outcome(null, describeFailure(result, leg, width));
            List<GridAStar.Point> path = result.path();
            line.addAll(line.isEmpty() ? path : path.subList(1, path.size()));
            waypointAt[leg + 1] = line.size() - 1;
        }

        int n = line.size();
        int[] ground = new int[n];
        int[] water = new int[n];
        boolean[] sideBySide = new boolean[n];
        for (int i = 0; i < n; i++) {
            GridAStar.Point p = line.get(i);
            TerrainColumn column = terrain.column(p.x(), p.z());
            ground[i] = column.groundY();
            water[i] = column.waterTop();
            sideBySide[i] = i > 0 && (p.x() == line.get(i - 1).x() || p.z() == line.get(i - 1).z());
        }
        int[] pinned = null;
        if (airHeights != null) {
            pinned = new int[n];
            java.util.Arrays.fill(pinned, HeightProfile.FREE);
            for (int w = 0; w < waypoints.size() && w < airHeights.size(); w++) {
                pinned[waypointAt[w]] = airHeights.get(w) != null ? airHeights.get(w) : HeightProfile.GROUNDED;
            }
        }
        HeightProfile.Result profile = HeightProfile.solve(ground, water, rules, sideBySide, pinned,
                landings(line, halfWidth));
        if (profile == null) {
            return new Outcome(null, "I can't get the road up or down to " + describeAir(waypoints, airHeights)
                    + " in time — it's too steep from the point before. Put the air point nearer the height of "
                    + "the ground around it, or further away.");
        }

        Set<GridAStar.Point> marked = new HashSet<>(waypoints);
        List<RoutePlan.Node> nodes = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            GridAStar.Point p = line.get(i);
            nodes.add(new RoutePlan.Node(p.x(), p.z(), ground[i], profile.walkwayY()[i],
                    profile.kind()[i], marked.contains(p)));
        }
        return new Outcome(new RoutePlan(List.copyOf(nodes), RoutePlan.measure(nodes)), null);
    }

    /** How sharp a bend has to be (angle between the headings either side) to get a landing. */
    static final double LANDING_TURN_DEGREES = 50;

    /**
     * Route blocks on a sharp curve, plus the road's half-width either side of it: the
     * walkway is asked to stay level there, so the inside of the bend isn't higher or lower
     * than the outside.
     */
    static boolean[] landings(List<GridAStar.Point> line, int halfWidth) {
        int n = line.size();
        boolean[] landing = new boolean[n];
        int k = 3;
        double threshold = Math.cos(Math.toRadians(LANDING_TURN_DEGREES));
        for (int i = k; i + k < n; i++) {
            GridAStar.Point a = line.get(i - k);
            GridAStar.Point b = line.get(i);
            GridAStar.Point c = line.get(i + k);
            double ax = b.x() - a.x(), az = b.z() - a.z(), cx = c.x() - b.x(), cz = c.z() - b.z();
            double cos = (ax * cx + az * cz) / (Math.hypot(ax, az) * Math.hypot(cx, cz));
            if (cos < threshold) {
                for (int j = Math.max(0, i - halfWidth - 1); j <= Math.min(n - 1, i + halfWidth + 1); j++) landing[j] = true;
            }
        }
        return landing;
    }

    private static String describeAir(List<GridAStar.Point> waypoints, List<Integer> airHeights) {
        List<String> spots = new ArrayList<>();
        for (int w = 0; w < waypoints.size(); w++) {
            if (airHeights != null && w < airHeights.size() && airHeights.get(w) != null) {
                spots.add("(" + waypoints.get(w).x() + ", " + airHeights.get(w) + ", " + waypoints.get(w).z() + ")");
            }
        }
        return spots.size() == 1 ? "the air point at " + spots.getFirst() : "the air points at " + String.join(", ", spots);
    }

    /** Player-facing: says which leg failed and where, in block coordinates. */
    static String describeFailure(GridAStar.Result result, int leg, int width) {
        GridAStar.Point at = result.stuckAt();
        String where = "(" + at.x() + ", " + at.z() + ")";
        String from = leg == 0 ? "the start" : "waypoint " + (leg + 1);
        String to = "waypoint " + (leg + 2);
        return switch (result.reason()) {
            case "blocked-start" -> (leg == 0 ? "The start" : "Waypoint " + (leg + 1)) + " at " + where
                    + " is on or right beside something built — a " + width
                    + "-wide road won't fit there. Move it a little.";
            case "blocked-goal" -> "Waypoint " + (leg + 2) + " at " + where
                    + " is on or right beside something built — a " + width
                    + "-wide road won't fit there. Move it a little.";
            case "node-cap" -> "The ground between " + from + " and " + to
                    + " is too tangled to work out — I got lost around " + where
                    + ". Try adding a waypoint near there.";
            default -> "I can't find a way through between " + from + " and " + to
                    + " — I got stuck around " + where + ". Something built or the world edge is in the way;"
                    + " try a waypoint that goes round it.";
        };
    }
}
