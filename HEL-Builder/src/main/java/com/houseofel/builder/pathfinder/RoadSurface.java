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
 *   <li>Any column with a neighbour one block lower becomes a stair facing <em>up</em> the
 *       step — from the lower neighbour towards itself — so its low front meets the lower
 *       block (Kyle, 2026-10-09: mixed slabs and stairs looked messy; every rise is now a
 *       stair, not only STEPS stretches). When several neighbours are lower (corners on a diagonal), the one along the
 *       road's main axis of travel wins. On a diagonal stretch this gives a staircase that
 *       climbs along whichever axis the road mostly runs, every stair backed by the block
 *       above it and fronted by the block below — never a stair facing sideways off a
 *       ledge, because a stair is only placed where a neighbour really is one lower.</li>
 *   <li>A column with a neighbour one block higher gets a bottom slab on top only where
 *       that neighbour's stair doesn't face it — beside a stair's side or back, where
 *       stepping up would otherwise need a jump.</li>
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
    /** Timber Boardwalk: everything sits one block up, and its edge beams move to the rail row. */
    private final boolean raised;
    private final int raise;

    public RoadSurface(PathStyle style, int width, List<RoutePlan.Node> nodes, RoadFootprint footprint) {
        this.road = style.road();
        this.width = width;
        this.nodes = nodes;
        this.footprint = footprint;
        this.along = RoadFootprint.alongDistances(nodes);
        this.raised = style.raised();
        this.raise = raised ? DeckLayout.BOARDWALK_RAISE : 0;
    }

    /**
     * What to lay in this road column (on the Boardwalk, its raised deck). Null for a BRIDGE
     * column — bridge decks come from {@link DeckLayout}; use {@link #slabAbove} for their
     * half-step joins.
     */
    public Placement at(RoadFootprint.Cell cell) {
        if (isBridge(cell)) return null;
        int h = height(cell);
        int x = cell.x();
        int z = cell.z();
        int[] travel = RoadFootprint.direction(nodes, cell.node());

        BlockFace stair = stairFacing(cell);
        if (stair != null) {
            return new Placement(road.stairs().pick(x, h, z, SALT_STAIRS), stair, null, null);
        }
        Material slab = slabAbove(cell);

        Material walkway;
        Axis axis = null;
        // On the raised boardwalk the edge beams sit on the rail row instead (DeckLayout).
        if (width >= 3 && cell.edge() && !raised) {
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
        // A log in the surface mix lies along the road, bark up, not end-grain up.
        if (axis == null && DeckLayout.isLog(walkway)) axis = Math.abs(travel[0]) >= Math.abs(travel[1]) ? Axis.X : Axis.Z;
        return new Placement(walkway, null, slab, axis);
    }

    /**
     * A bridge deck column that steps up from a lower neighbour: the style's stair, facing up
     * the step, instead of a flat deck block — so a climbing deck is a staircase like the road
     * (Kyle, 2026-10-09). Null when the deck block is level there.
     */
    public Placement deckStair(RoadFootprint.Cell cell) {
        BlockFace facing = stairFacing(cell);
        if (facing == null) return null;
        return new Placement(road.stairs().pick(cell.x(), height(cell), cell.z(), SALT_STAIRS), facing, null, null);
    }

    public boolean isBridge(RoadFootprint.Cell cell) {
        return nodes.get(cell.node()).kind() == HeightProfile.Kind.BRIDGE;
    }

    /** Walkway (or deck) height of a column: the plan's, raised on the Boardwalk. */
    public int height(RoadFootprint.Cell cell) {
        return cell.walkwayY() + raise;
    }

    /** The Boardwalk's first and last road columns step down to the ground with a stair. */
    public boolean isBoardwalkEnd(RoadFootprint.Cell cell) {
        return raised && !isBridge(cell) && (cell.node() == 0 || cell.node() == nodes.size() - 1);
    }

    /** Stair facing for this column, or null: a column with a lower neighbour, or a boardwalk end. */
    BlockFace stairFacing(RoadFootprint.Cell cell) {
        if (road.stairs() == null || RoadFootprint.isPlatformEnd(nodes, cell.node())) return null;
        int[] travel = RoadFootprint.direction(nodes, cell.node());
        if (isBoardwalkEnd(cell)) {
            BlockFace along = cardinal(travel);
            return cell.node() == 0 ? along : along.getOppositeFace();
        }
        int h = height(cell);
        boolean alongX = Math.abs(travel[0]) >= Math.abs(travel[1]);
        BlockFace best = null;
        for (BlockFace towardLower : new BlockFace[]{BlockFace.WEST, BlockFace.EAST, BlockFace.NORTH, BlockFace.SOUTH}) {
            RoadFootprint.Cell n = neighbour(cell, towardLower);
            if (n == null || height(n) != h - 1) continue;
            // A ridge (lower on both sides of this axis) isn't a stair either way: one side would
            // meet its back (Kyle, 2026-10-11: "blocked by a backward stairs").
            RoadFootprint.Cell other = neighbour(cell, towardLower.getOppositeFace());
            if (other != null && height(other) < h) continue;
            BlockFace uphill = towardLower.getOppositeFace();
            boolean onMainAxis = (towardLower.getModX() != 0) == alongX;
            if (best == null || onMainAxis) {
                best = uphill;
                if (onMainAxis) break;
            }
        }
        return best;
    }

    /**
     * A bottom half-step slab on top of this column when a road or deck neighbour is one
     * higher and isn't a stair itself — also how a bridge deck and the road meet when the
     * deck is a block off the road.
     */
    public Material slabAbove(RoadFootprint.Cell cell) {
        int h = height(cell);
        for (BlockFace face : new BlockFace[]{BlockFace.WEST, BlockFace.EAST, BlockFace.NORTH, BlockFace.SOUTH}) {
            RoadFootprint.Cell n = neighbour(cell, face);
            if (n == null || height(n) != h + 1) continue;
            // Walking from here onto n (direction face) meets its low front only when it faces that way.
            if (stairFacing(n) != face) return road.slab().pick(cell.x(), h + 1, cell.z(), SALT_SLAB);
        }
        return null;
    }

    /**
     * A railing on top of this column: a side column (never the route's own) standing two
     * or more above a road column beside it — the cliff beside a ladder, or the wall
     * between two hairpin legs — so nobody steps off a drop. Not on the raised boardwalk
     * (its rail row does that) or under a half-step.
     */
    public boolean dropRail(RoadFootprint.Cell cell) {
        if (raised || isBridge(cell) || slabAbove(cell) != null) return false;
        RoutePlan.Node node = nodes.get(cell.node());
        if (cell.x() == node.x() && cell.z() == node.z()) return false;
        int h = height(cell);
        for (BlockFace face : new BlockFace[]{BlockFace.WEST, BlockFace.EAST, BlockFace.NORTH, BlockFace.SOUTH}) {
            RoadFootprint.Cell n = neighbour(cell, face);
            if (n != null && h - height(n) >= 2) return true;
        }
        return false;
    }

    boolean needsSlab(RoadFootprint.Cell cell) {
        return slabAbove(cell) != null;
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

    /** Every footprint column counts as a neighbour, bridge decks included, so joins line up. */
    private RoadFootprint.Cell neighbour(RoadFootprint.Cell cell, BlockFace face) {
        return footprint.at(cell.x() + face.getModX(), cell.z() + face.getModZ());
    }

    private static BlockFace cardinal(int[] travel) {
        if (Math.abs(travel[0]) >= Math.abs(travel[1])) return travel[0] >= 0 ? BlockFace.EAST : BlockFace.WEST;
        return travel[1] >= 0 ? BlockFace.SOUTH : BlockFace.NORTH;
    }
}
