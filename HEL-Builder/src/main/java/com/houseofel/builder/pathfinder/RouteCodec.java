package com.houseofel.builder.pathfinder;

import java.util.ArrayList;
import java.util.List;

/**
 * Plain-string form of a planned route for the job's YAML save file, so a restarted job
 * builds exactly the route that was previewed — it is never re-planned. One line per route
 * block: {@code x,z,groundY,walkwayY,KIND,waypoint}. Pure, round-trip tested.
 */
public final class RouteCodec {

    private RouteCodec() {}

    public static List<String> encode(List<RoutePlan.Node> nodes) {
        List<String> lines = new ArrayList<>(nodes.size());
        for (RoutePlan.Node n : nodes) {
            lines.add(n.x() + "," + n.z() + "," + n.groundY() + "," + n.walkwayY() + "," + n.kind().name()
                    + "," + (n.waypoint() ? 1 : 0));
        }
        return lines;
    }

    public static List<RoutePlan.Node> decode(List<String> lines) {
        List<RoutePlan.Node> nodes = new ArrayList<>(lines.size());
        for (String line : lines) {
            String[] p = line.split(",");
            nodes.add(new RoutePlan.Node(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]),
                    Integer.parseInt(p[3]), HeightProfile.Kind.valueOf(p[4]), "1".equals(p[5])));
        }
        return List.copyOf(nodes);
    }

    /** One block position as a single long — for the job's "already credited" set. */
    public static long blockKey(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }
}
