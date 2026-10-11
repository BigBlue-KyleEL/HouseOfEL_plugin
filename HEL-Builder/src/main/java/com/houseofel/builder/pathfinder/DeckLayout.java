package com.houseofel.builder.pathfinder;

import org.bukkit.Axis;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pathfinder Phase 3: everything the road job builds that isn't road surface — bridge
 * decks over BRIDGE stretches, and for the Timber Boardwalk the whole road raised as a
 * deck. Pure: it only reads the plan, so a resumed job gets the identical layout.
 *
 * <p><b>Decked route blocks.</b> Every BRIDGE block, and on the Boardwalk every block. A
 * deck sits at the plan's walkway height (what the preview showed), plus
 * {@link #BOARDWALK_RAISE} on the Boardwalk.
 *
 * <p><b>Rails.</b> The walkable deck is the road's width; the rail row is the ring of
 * columns just outside it — every off-road column touching a deck column, sideways or
 * corner-to-corner. Tracing the ring this way makes a diagonal edge a 4-connected staircase
 * of rail (two cells per diagonal step), so fences and walls join up with no corner gap to
 * slip through; on a turn the ring simply follows the outer edge of the swept footprint.
 * Ring columns past the very start or end of the route are dropped so a boardwalk's
 * entrance isn't railed shut. Each rail column carries an edge row at deck level (a log
 * beam laid along the route, or the stone styles' deck edge) with the railing on top.
 *
 * <p><b>Rail posts.</b> Along each decked stretch, at its start, its end and every
 * {@link #POST_EVERY} blocks between (measured along the route), the rail column nearest
 * the route block on each side becomes a rail post: the railing there is the style's post.
 *
 * <p><b>Pillars</b> (Kyle, 2026-10-11: fewer, not "spamming them everywhere"). Chosen
 * separately from the rail posts, from the plan's ground heights:
 * <ul>
 *   <li>each decked stretch's ends, where the deck there is off the ground;</li>
 *   <li>between them, spaced by how tall the pillar would be ({@link #pillarSpacing}): every
 *       4 when short, 8 when middling, 12 when tall;</li>
 *   <li>one pillar under the middle of a deck up to {@link #SINGLE_PILLAR_MAX_WIDTH} wide,
 *       a pair under the rails on wider ones;</li>
 *   <li>never one within {@link #MIN_PILLAR_GAP} of another (turns and hairpins).</li>
 * </ul>
 * Each runs from just under the deck down to the first solid block (at most
 * {@link #MAX_PILLAR_DEPTH}; deeper and that pillar is skipped), sunk one block into it, with
 * an upside-down stair bracing the deck on each side of its top, along the route.
 */
public final class DeckLayout {

    /** Blocks between rail posts, along the route. */
    public static final int POST_EVERY = 4;
    /** No pillar closer than this (straight-line) to another pillar. */
    public static final int MIN_PILLAR_GAP = 4;
    /** Decks up to this wide stand on one middle pillar; wider ones on a pair under the rails. */
    public static final int SINGLE_PILLAR_MAX_WIDTH = 3;
    /**
     * Deepest pillar; a deeper drop skips that pillar (the deck spans it). 64 since ravines
     * are bridged too (2026-10-09) — most ravines and cliffs bottom out within that.
     */
    public static final int MAX_PILLAR_DEPTH = 64;
    /** How far the Timber Boardwalk's deck sits above the planned walkway. */
    public static final int BOARDWALK_RAISE = 1;
    /** Pillars change to the "near water" mix this far above the water surface. */
    public static final int NEAR_WATER_ABOVE = 1;

    static final int SALT_DECK = 5;
    static final int SALT_EDGE = 6;
    static final int SALT_RAILING = 7;
    static final int SALT_PILLAR = 8;
    static final int SALT_BRACE = 9;

    public enum Kind { ROAD, DECK, RAIL }

    /**
     * One column of work, in the order the Helper does them.
     *
     * @param node route block it belongs to (height comes from it)
     * @param left which side of the route, looking along it (rails)
     * @param post a post-and-pillar column (rails only)
     */
    public record Work(int x, int z, int node, Kind kind, boolean left, boolean post) {}

    /** One block to place: material plus the bits of state it needs. */
    public record Block(Material material, Axis axis, boolean topSlab, Set<BlockFace> connections) {
        static Block of(Material material) {
            return new Block(material, null, false, Set.of());
        }
    }

    /** One pillar block at height {@code y}. */
    public record PillarBlock(int y, Block block) {}

    /** An upside-down stair under the deck beside a pillar's top, its back to the pillar. */
    public record Brace(int x, int z, BlockFace facing) {}

    private final PathStyle.Bridge bridge;
    private final List<RoutePlan.Node> nodes;
    private final RoadFootprint footprint;
    private final int raise;
    private final boolean[] decked;
    private final double[] along;
    private final List<Work> work;
    private final Map<Long, Work> rails = new HashMap<>();
    private final Map<Long, Integer> pillars = new HashMap<>();

    public DeckLayout(PathStyle style, int width, List<RoutePlan.Node> nodes, RoadFootprint footprint) {
        this.bridge = style.bridge();
        this.nodes = nodes;
        this.footprint = footprint;
        this.raise = style.raised() ? BOARDWALK_RAISE : 0;
        this.decked = new boolean[nodes.size()];
        for (int i = 0; i < nodes.size(); i++) {
            decked[i] = style.raised() || nodes.get(i).kind() == HeightProfile.Kind.BRIDGE;
        }
        this.along = RoadFootprint.alongDistances(nodes);
        List<Work> railCells = railRing(width);
        for (Work rail : railCells) rails.put(RoadFootprint.key(rail.x(), rail.z()), rail);
        this.work = interleave(railCells);
        placePillars(width);
    }

    // --- Queries -------------------------------------------------------------------------

    /** Every column of work: each route block's road/deck columns, then its rail columns. */
    public List<Work> work() { return work; }

    public boolean decked(int node) { return decked[node]; }

    /** Deck (or walkway) height at a route block: the plan's walkway, raised on the Boardwalk. */
    public int deckY(int node) { return nodes.get(node).walkwayY() + raise; }

    public int raise() { return raise; }

    /**
     * Deck (or walkway) height at a column: a road column's own height (column by column,
     * see RoadFootprint), raised on the Boardwalk; a rail column sits level with the
     * highest deck beside it, so the edge row and railing follow the deck as it steps
     * (Kyle, 2026-10-09: rails at their route block's height left gaps and odd steps).
     */
    public int deckAt(int x, int z) {
        RoadFootprint.Cell cell = footprint.at(x, z);
        if (cell != null) return cell.walkwayY() + raise;
        Work rail = rails.get(RoadFootprint.key(x, z));
        int best = Integer.MIN_VALUE;
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            RoadFootprint.Cell n = footprint.at(x + d[0], z + d[1]);
            if (n != null) best = Math.max(best, n.walkwayY() + raise);
        }
        if (best == Integer.MIN_VALUE) {
            for (int[] d : new int[][]{{1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) {
                RoadFootprint.Cell n = footprint.at(x + d[0], z + d[1]);
                if (n != null) best = Math.max(best, n.walkwayY() + raise);
            }
        }
        if (best != Integer.MIN_VALUE) return best;
        return rail != null ? deckY(rail.node()) : Integer.MIN_VALUE;
    }

    public Work railAt(int x, int z) { return rails.get(RoadFootprint.key(x, z)); }

    /** True when a pillar stands under this column (a deck column or a rail column). */
    public boolean pillarAt(int x, int z) { return pillars.containsKey(RoadFootprint.key(x, z)); }

    /** Every pillar column as {x, z}, sorted. */
    public List<int[]> pillarColumns() {
        List<int[]> out = new ArrayList<>();
        for (long k : pillars.keySet()) out.add(new int[]{(int) (k >> 32), (int) k});
        out.sort(Comparator.<int[]>comparingInt(c -> c[0]).thenComparingInt(c -> c[1]));
        return out;
    }

    /**
     * How tall the pillar under a route block would be, from the plan's ground: blocks
     * between the deck and the ground (0 or less when the deck sits on the ground).
     */
    public int pillarHeight(int node) {
        return deckY(node) - 1 - nodes.get(node).groundY();
    }

    /** Blocks between pillars along the route, by how tall they are. */
    public static int pillarSpacing(int height) {
        return height <= 6 ? 4 : height <= 16 ? 8 : 12;
    }

    /**
     * The braces beside a pillar's top: the columns either side of it along the route that
     * carry deck (or edge row) at the same height, each an upside-down stair facing the pillar.
     */
    public List<Brace> braces(int x, int z) {
        Integer node = pillars.get(RoadFootprint.key(x, z));
        if (node == null) return List.of();
        int top = deckAt(x, z);
        boolean alongX = travelAxis(node) == Axis.X;
        List<Brace> out = new ArrayList<>(2);
        for (int s : new int[]{-1, 1}) {
            int bx = alongX ? x + s : x;
            int bz = alongX ? z : z + s;
            if (footprint.at(bx, bz) == null && railAt(bx, bz) == null) continue;
            if (deckAt(bx, bz) != top) continue;
            BlockFace facing = alongX ? (s < 0 ? BlockFace.EAST : BlockFace.WEST)
                    : (s < 0 ? BlockFace.SOUTH : BlockFace.NORTH);
            out.add(new Brace(bx, bz, facing));
        }
        return out;
    }

    /** Number of separate bridge stretches (BRIDGE runs) and their total length along the route. */
    public int bridgeCount() {
        int count = 0;
        for (int i = 0; i < nodes.size(); i++) {
            if (isBridge(i) && (i == 0 || !isBridge(i - 1))) count++;
        }
        return count;
    }

    public double bridgeLength() {
        double length = 0;
        for (int i = 1; i < nodes.size(); i++) {
            if (isBridge(i)) length += along[i] - along[i - 1];
        }
        return length;
    }

    public boolean isBridge(int node) {
        return nodes.get(node).kind() == HeightProfile.Kind.BRIDGE;
    }

    // --- Blocks --------------------------------------------------------------------------

    /** A bridge deck block (the Boardwalk's raised road deck comes from RoadSurface instead). */
    public Block deck(Work cell) {
        Material m = bridge.deck().pick(cell.x(), deckAt(cell.x(), cell.z()), cell.z(), SALT_DECK);
        return new Block(m, null, isSlab(m), Set.of());
    }

    /** The edge row under the railing, at deck level. */
    public Block edge(Work rail) {
        Material m = bridge.deckEdge().pick(rail.x(), deckAt(rail.x(), rail.z()), rail.z(), SALT_EDGE);
        return new Block(m, isLog(m) ? travelAxis(rail.node()) : null, isSlab(m), Set.of());
    }

    /** The railing (or rail post) one above the edge row, joined to its rail neighbours. */
    public Block railing(Work rail) {
        int y = deckAt(rail.x(), rail.z()) + 1;
        if (rail.post() && bridge.railPost() != null) {
            Material post = bridge.railPost();
            return new Block(post, isLog(post) ? Axis.Y : null, false, Set.of());
        }
        Material m = bridge.railing().pick(rail.x(), y, rail.z(), SALT_RAILING);
        Set<BlockFace> joins = EnumSet.noneOf(BlockFace.class);
        for (BlockFace face : new BlockFace[]{BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST}) {
            Work n = railAt(rail.x() + face.getModX(), rail.z() + face.getModZ());
            if (n != null && deckAt(n.x(), n.z()) == y - 1) joins.add(face);
        }
        return new Block(m, null, false, Set.copyOf(joins));
    }

    /**
     * The pillar under a post column: from just under the deck down to {@code bedY}, which
     * is replaced too ("sunk one into the bed") when {@code sink}. Cap at the top for styles
     * with one, footing at the bottom, the near-water mix at or just above the water. Empty
     * when there's no drop under the deck or the bed is deeper than {@link #MAX_PILLAR_DEPTH}.
     *
     * @param bedY     first solid block under the deck, or {@link Integer#MIN_VALUE} if none was found
     * @param waterTop highest water under the deck, or {@link TerrainColumn#NO_WATER}
     */
    public List<PillarBlock> pillar(Work rail, int bedY, int waterTop, boolean sink) {
        int top = deckAt(rail.x(), rail.z()) - 1;
        if (bedY == Integer.MIN_VALUE || bedY >= top || top - bedY > MAX_PILLAR_DEPTH) return List.of();
        int bottom = sink ? bedY : bedY + 1;
        List<PillarBlock> blocks = new ArrayList<>();
        for (int y = top; y >= bottom; y--) {
            Material m;
            if (y == top && bridge.caps() != null) {
                m = bridge.caps();
            } else if (y == bottom && bridge.footing() != null) {
                m = bridge.footing().pick(rail.x(), y, rail.z(), SALT_PILLAR);
            } else if (bridge.nearWater() != null && waterTop != TerrainColumn.NO_WATER
                    && y <= waterTop + NEAR_WATER_ABOVE) {
                m = bridge.nearWater().pick(rail.x(), y, rail.z(), SALT_PILLAR);
            } else {
                m = bridge.pillar().pick(rail.x(), y, rail.z(), SALT_PILLAR);
            }
            blocks.add(new PillarBlock(y, new Block(m, isLog(m) ? Axis.Y : null, false, Set.of())));
        }
        return blocks;
    }

    /** The stair a brace is made of: the style's own road stairs. */
    public Material brace(Brace b, int y, PathStyle.Road road) {
        return road.stairs().pick(b.x(), y, b.z(), SALT_BRACE);
    }

    // --- Layout --------------------------------------------------------------------------

    /** Picks the pillar columns (see the class comment): stretch ends first, then the spans between. */
    private void placePillars(int width) {
        List<Integer> ends = new ArrayList<>();
        List<Integer> between = new ArrayList<>();
        int i = 0;
        while (i < nodes.size()) {
            if (!decked[i]) {
                i++;
                continue;
            }
            int start = i;
            while (i + 1 < nodes.size() && decked[i + 1]) i++;
            int end = i;
            if (pillarHeight(start) > 0) ends.add(start);
            if (end != start && pillarHeight(end) > 0) ends.add(end);
            double last = along[start];
            for (int k = start + 1; k < end; k++) {
                int h = pillarHeight(k);
                if (h <= 0) continue;
                if (along[k] - last >= pillarSpacing(h) - 1e-9 && along[end] - along[k] >= MIN_PILLAR_GAP - 1e-9) {
                    between.add(k);
                    last = along[k];
                }
            }
            i++;
        }
        List<Integer> order = new ArrayList<>(ends);
        order.addAll(between);
        boolean single = width <= SINGLE_PILLAR_MAX_WIDTH;
        List<int[]> kept = new ArrayList<>();
        for (int node : order) {
            RoutePlan.Node n = nodes.get(node);
            List<int[]> columns = new ArrayList<>(2);
            if (single) {
                columns.add(new int[]{n.x(), n.z()});
            } else {
                for (boolean left : new boolean[]{true, false}) {
                    work.stream()
                            .filter(r -> r.kind() == Kind.RAIL && r.node() == node && r.left() == left)
                            .min(Comparator.comparingDouble((Work r) -> Math.hypot(r.x() - n.x(), r.z() - n.z()))
                                    .thenComparingInt(Work::x).thenComparingInt(Work::z))
                            .ifPresent(r -> columns.add(new int[]{r.x(), r.z()}));
                }
            }
            for (int[] c : columns) {
                boolean crowded = kept.stream().anyMatch(k -> k[2] != node
                        && Math.hypot(c[0] - k[0], c[1] - k[1]) < MIN_PILLAR_GAP - 1e-9);
                if (crowded) continue;
                kept.add(new int[]{c[0], c[1], node});
                pillars.put(RoadFootprint.key(c[0], c[1]), node);
            }
        }
    }

    private List<Work> railRing(int width) {
        double reach = PathWidths.halfWidth(width) + 0.5;
        Map<Long, Work> ring = new HashMap<>();
        Map<Long, Double> ringDist = new HashMap<>();
        for (RoadFootprint.Cell cell : footprint.cells()) {
            if (!decked[cell.node()]) continue;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    int x = cell.x() + dx;
                    int z = cell.z() + dz;
                    if (footprint.at(x, z) != null || RoadFootprint.beyondEnd(nodes, x, z, reach + 1)) continue;
                    RoutePlan.Node node = nodes.get(cell.node());
                    double d = Math.hypot(x - node.x(), z - node.z());
                    long k = RoadFootprint.key(x, z);
                    Double best = ringDist.get(k);
                    if (best == null || d < best - 1e-9
                            || (Math.abs(d - best) <= 1e-9 && cell.node() < ring.get(k).node())) {
                        ringDist.put(k, d);
                        int[] dir = RoadFootprint.direction(nodes, cell.node());
                        long cross = (long) dir[0] * (z - node.z()) - (long) dir[1] * (x - node.x());
                        ring.put(k, new Work(x, z, cell.node(), Kind.RAIL, cross < 0, false));
                    }
                }
            }
        }
        // Posts: per decked stretch, its ends and every POST_EVERY along it, nearest rail each side.
        Map<Long, Work> withPosts = new HashMap<>(ring);
        for (int node : postNodes()) {
            for (boolean left : new boolean[]{true, false}) {
                RoutePlan.Node n = nodes.get(node);
                ring.values().stream()
                        .filter(r -> r.node() == node && r.left() == left)
                        .min(Comparator.comparingDouble((Work r) -> Math.hypot(r.x() - n.x(), r.z() - n.z()))
                                .thenComparingInt(Work::x).thenComparingInt(Work::z))
                        .ifPresent(r -> withPosts.put(RoadFootprint.key(r.x(), r.z()),
                                new Work(r.x(), r.z(), r.node(), Kind.RAIL, r.left(), true)));
            }
        }
        List<Work> sorted = new ArrayList<>(withPosts.values());
        sorted.sort(Comparator.comparingInt(Work::node).thenComparing(Work::left, Comparator.reverseOrder())
                .thenComparingInt(Work::x).thenComparingInt(Work::z));
        return sorted;
    }

    /** Route blocks that get posts: each decked stretch's ends and every POST_EVERY between. */
    List<Integer> postNodes() {
        List<Integer> posts = new ArrayList<>();
        int i = 0;
        while (i < nodes.size()) {
            if (!decked[i]) {
                i++;
                continue;
            }
            int start = i;
            while (i + 1 < nodes.size() && decked[i + 1]) i++;
            int end = i;
            posts.add(start);
            for (int k = start + 1; k < end; k++) {
                int now = (int) Math.floor((along[k] - along[start]) / POST_EVERY);
                int before = (int) Math.floor((along[k - 1] - along[start]) / POST_EVERY);
                if (now != before) posts.add(k);
            }
            if (end != start) posts.add(end);
            i++;
        }
        return posts;
    }

    /** Footprint cells in their order, each route block's rail cells straight after its own cells. */
    private List<Work> interleave(List<Work> railCells) {
        Map<Integer, List<Work>> railsByNode = new HashMap<>();
        for (Work rail : railCells) railsByNode.computeIfAbsent(rail.node(), n -> new ArrayList<>()).add(rail);
        List<Work> out = new ArrayList<>(footprint.cells().size() + railCells.size());
        List<RoadFootprint.Cell> cells = footprint.cells();
        for (int i = 0; i < cells.size(); i++) {
            RoadFootprint.Cell cell = cells.get(i);
            out.add(new Work(cell.x(), cell.z(), cell.node(), decked[cell.node()] ? Kind.DECK : Kind.ROAD,
                    cell.left(), false));
            boolean lastOfNode = i + 1 == cells.size() || cells.get(i + 1).node() != cell.node();
            if (lastOfNode) out.addAll(railsByNode.getOrDefault(cell.node(), List.of()));
        }
        return List.copyOf(out);
    }

    private Axis travelAxis(int node) {
        int[] dir = RoadFootprint.direction(nodes, node);
        return Math.abs(dir[0]) >= Math.abs(dir[1]) ? Axis.X : Axis.Z;
    }

    static boolean isLog(Material m) {
        String name = m.name();
        return name.endsWith("_LOG") || name.endsWith("_WOOD") || name.endsWith("_STEM") || name.endsWith("_HYPHAE");
    }

    static boolean isSlab(Material m) {
        return m.name().endsWith("_SLAB");
    }
}
