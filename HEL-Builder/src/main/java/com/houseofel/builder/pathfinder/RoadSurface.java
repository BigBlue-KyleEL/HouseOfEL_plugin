package com.houseofel.builder.pathfinder;

import org.bukkit.Axis;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;

import java.util.List;

/**
 * Decides what Pass 3 lays in each road column: the walkway block, whether it's a stair
 * (and which way it faces), whether a half-step slab goes on top, and the log axis for
 * edge beams. Pure — it only reads the plan — so the same column always gets the same
 * answer, before and after a restart.
 *
 * <p><b>Stairs and slabs, including diagonals.</b> Each column's choice comes from the
 * real walkway heights of its four side-by-side road neighbours, not from the route's
 * heading alone:
 * <ul>
 *   <li>A STEPS column with a neighbour one block lower becomes a stair facing <em>up</em> the
 *       step — from the lower neighbour towards itself — so its low front meets the lower
 *       block. When several neighbours are lower (corners on a diagonal), the one along the
 *       road's main axis of travel wins. On a diagonal stretch this gives a staircase that
 *       climbs along whichever axis the road mostly runs, every stair backed by the block
 *       above it and fronted by the block below — never a stair facing sideways off a
 *       ledge, because a stair is only placed where a neighbour really is one lower.</li>
 *   <li>A column with a neighbour one block higher that isn't itself a stair gets a bottom
 *       slab on top: the half-step in front of a single rise, and every step on styles with
 *       no stairs (Dirt Trail, Gravel Path).</li>
 * </ul>
 * Road accents and kerbs only appear on roads 3+ wide; accent spacing is measured along the
 * route (see {@link RoadFootprint#alongDistances}), not by world coordinates.
 */
public final class RoadSurface {

    static final int SALT_SURFACE = 1;
    static final int SALT_KERB = 2;
    static final int SALT_STAIRS = 3;
    static final int SALT_SLAB = 4;

    /**
     * @param walkway     block at the walkway height
     * @param stairFacing set when {@code walkway} is a stair: the way it faces (uphill)
     * @param slabAbove   a bottom slab to place one block above, or null
     * @param beamAxis    set when {@code walkway} is a log laid along the road
     */
    public record Placement(Material walkway, BlockFace stairFacing, Material slabAbove, Axis beamAxis) {}

    private final PathStyle.Road road;
    private final int width;
    private final List<RoutePlan.Node> nodes;
    private final RoadFootprint footprint;
    private final double[] along;

    public RoadSurface(PathStyle style, int width, List<RoutePlan.Node> nodes, RoadFootprint footprint) {
        this.road = style.road();
        this.width = width;
        this.nodes = nodes;
        this.footprint = footprint;
        this.along = RoadFootprint.alongDistances(nodes);
    }

    /** What to lay in this column; null for a BRIDGE column (left as a gap until Phase 3). */
    public Placement at(RoadFootprint.Cell cell) {
        if (!builds(cell)) return null;
        int h = height(cell);
        int x = cell.x();
        int z = cell.z();
        int[] travel = RoadFootprint.direction(nodes, cell.node());

        BlockFace stair = stairFacing(cell, travel);
        if (stair != null) {
            return new Placement(road.stairs().pick(x, h, z, SALT_STAIRS), stair, null, null);
        }
        Material slab = needsSlab(cell) ? road.slab().pick(x, h + 1, z, SALT_SLAB) : null;

        Material walkway;
        Axis axis = null;
        if (width >= 3 && cell.edge()) {
            if (accentHere(cell)) {
                walkway = road.accent().material();
            } else if (road.kerb() != null) {
                walkway = road.kerb().pick(x, h, z, SALT_KERB);
                if (road.kerbIsBeam()) axis = Math.abs(travel[0]) >= Math.abs(travel[1]) ? Axis.X : Axis.Z;
            } else {
                walkway = road.surface().pick(x, h, z, SALT_SURFACE);
            }
        } else {
            walkway = road.surface().pick(x, h, z, SALT_SURFACE);
        }
        // A dirt path under anything solid reverts to dirt; use coarse dirt so it stays put.
        if (slab != null && walkway == Material.DIRT_PATH) walkway = Material.COARSE_DIRT;
        return new Placement(walkway, null, slab, axis);
    }

    /** BRIDGE columns are skipped in every Phase 2 pass. */
    public boolean builds(RoadFootprint.Cell cell) {
        return nodes.get(cell.node()).kind() != HeightProfile.Kind.BRIDGE;
    }

    public int height(RoadFootprint.Cell cell) {
        return nodes.get(cell.node()).walkwayY();
    }

    /** Stair facing for a STEPS column with a lower neighbour, or null. */
    BlockFace stairFacing(RoadFootprint.Cell cell, int[] travel) {
        if (road.stairs() == null || nodes.get(cell.node()).kind() != HeightProfile.Kind.STEPS) return null;
        int h = height(cell);
        boolean alongX = Math.abs(travel[0]) >= Math.abs(travel[1]);
        BlockFace best = null;
        for (BlockFace towardLower : new BlockFace[]{BlockFace.WEST, BlockFace.EAST, BlockFace.NORTH, BlockFace.SOUTH}) {
            RoadFootprint.Cell n = neighbour(cell, towardLower);
            if (n == null || height(n) != h - 1) continue;
            BlockFace uphill = towardLower.getOppositeFace();
            boolean onMainAxis = (towardLower.getModX() != 0) == alongX;
            if (best == null || onMainAxis) {
                best = uphill;
                if (onMainAxis) break;
            }
        }
        return best;
    }

    /** True when a neighbour is one higher and won't be a stair itself — a half-step goes here. */
    boolean needsSlab(RoadFootprint.Cell cell) {
        int h = height(cell);
        for (BlockFace face : new BlockFace[]{BlockFace.WEST, BlockFace.EAST, BlockFace.NORTH, BlockFace.SOUTH}) {
            RoadFootprint.Cell n = neighbour(cell, face);
            if (n == null || height(n) != h + 1) continue;
            if (stairFacing(n, RoadFootprint.direction(nodes, n.node())) == null) return true;
        }
        return false;
    }

    /** Edge accent at the first route block past each multiple of the spacing. */
    boolean accentHere(RoadFootprint.Cell cell) {
        PathStyle.Accent accent = road.accent();
        if (accent == null || width < 3 || !cell.edge()) return false;
        int i = cell.node();
        int multiple = (int) Math.floor(along[i] / accent.every());
        int before = i == 0 ? -1 : (int) Math.floor(along[i - 1] / accent.every());
        if (multiple == before || multiple == 0) return false;
        return accent.sides() == PathStyle.Accent.Sides.BOTH || cell.left() == (multiple % 2 == 0);
    }

    private RoadFootprint.Cell neighbour(RoadFootprint.Cell cell, BlockFace face) {
        RoadFootprint.Cell n = footprint.at(cell.x() + face.getModX(), cell.z() + face.getModZ());
        return n != null && builds(n) ? n : null;
    }
}
