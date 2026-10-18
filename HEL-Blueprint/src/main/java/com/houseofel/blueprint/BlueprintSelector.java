package com.houseofel.blueprint;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Decides which tile is active from the current placements. Pure logic, main thread only.
 *
 * <ul>
 *   <li>A placement belongs to a tile when its display_name equals the tile id. Others are ignored.</li>
 *   <li>Several placements of the same tile count as one.</li>
 *   <li>At most one tile is active; the most recently shared one wins. placements.json has no
 *       timestamps, so "recent" is the order this selector first saw each tile (file order for
 *       tiles that show up in the same read).</li>
 *   <li>The active tile ends when its last placement disappears (or on {@link #dismissActive()}).</li>
 * </ul>
 */
final class BlueprintSelector {

    /** What changed in one {@link #update}. */
    record Decision(String previousTileId, Tile tile, Placement placement,
                    boolean tileChanged, boolean placementChanged,
                    String supersededTileId, List<String> warnings,
                    List<String> ignoredNames, int duplicates) {

        boolean changed() {
            return tileChanged || placementChanged;
        }
    }

    private final Map<String, Long> firstSeen = new HashMap<>();
    private final Set<String> dismissed = new HashSet<>();
    private long nextSeq;
    private String activeTileId;
    private Placement activePlacement;
    private String pendingRestore;
    private List<Placement> lastPlacements = List.of();

    /** Seed from active.json at startup: that tile stays active if it's still shared. */
    void restore(String tileId) {
        activeTileId = tileId;
        pendingRestore = tileId;
    }

    String activeTileId() {
        return activeTileId;
    }

    Placement activePlacement() {
        return activePlacement;
    }

    /** /blueprint clear: drop the active tile until its placement is unshared and shared again. */
    void dismissActive() {
        if (activeTileId != null) {
            dismissed.add(activeTileId);
        }
    }

    void clearDismissed() {
        dismissed.clear();
    }

    List<Placement> lastPlacements() {
        return lastPlacements;
    }

    Decision update(List<Placement> placements, TileCatalog catalog) {
        lastPlacements = List.copyOf(placements);

        Map<String, List<Placement>> byTile = new LinkedHashMap<>();
        List<String> ignored = new ArrayList<>();
        for (Placement p : placements) {
            if (catalog.get(p.displayName()) != null) {
                byTile.computeIfAbsent(p.displayName(), k -> new ArrayList<>()).add(p);
            } else if (!ignored.contains(p.displayName())) {
                ignored.add(p.displayName());
            }
        }

        firstSeen.keySet().retainAll(byTile.keySet());
        dismissed.retainAll(byTile.keySet());
        for (String id : byTile.keySet()) {
            firstSeen.computeIfAbsent(id, k -> nextSeq++);
        }
        if (pendingRestore != null) {
            if (byTile.containsKey(pendingRestore)) {
                firstSeen.put(pendingRestore, nextSeq++);
            }
            pendingRestore = null;
        }

        String newest = null;
        long best = Long.MIN_VALUE;
        for (String id : byTile.keySet()) {
            long seq = firstSeen.get(id);
            if (!dismissed.contains(id) && seq > best) {
                best = seq;
                newest = id;
            }
        }

        String previous = activeTileId;
        Placement previousPlacement = activePlacement;
        Tile tile = catalog.get(newest);
        List<Placement> group = newest == null ? List.of() : byTile.get(newest);
        Placement chosen = newest == null ? null : pick(tile, group);

        boolean tileChanged = !Objects.equals(previous, newest);
        boolean placementChanged = !tileChanged && chosen != null && !samePlace(previousPlacement, chosen);
        String superseded = tileChanged && previous != null && newest != null
                && byTile.containsKey(previous) && !dismissed.contains(previous) ? previous : null;

        List<String> warnings = (tileChanged || placementChanged) && tile != null
                ? warnings(tile, group, chosen) : List.of();

        activeTileId = newest;
        activePlacement = chosen;
        return new Decision(previous, tile, chosen, tileChanged, placementChanged, superseded,
                warnings, List.copyOf(ignored), Math.max(0, group.size() - 1));
    }

    /** Prefer a duplicate that sits exactly on the tile origin. */
    private static Placement pick(Tile tile, List<Placement> group) {
        for (Placement p : group) {
            if (p.hasOrigin(tile.ox(), tile.oy(), tile.oz())) {
                return p;
            }
        }
        return group.getFirst();
    }

    private static boolean samePlace(Placement a, Placement b) {
        return a != null && a.x() == b.x() && a.y() == b.y() && a.z() == b.z()
                && Objects.equals(a.dimension(), b.dimension())
                && Objects.equals(a.rotation(), b.rotation()) && Objects.equals(a.mirror(), b.mirror());
    }

    static List<String> warnings(Tile tile, List<Placement> group, Placement chosen) {
        List<String> out = new ArrayList<>();
        if (!chosen.hasOrigin(tile.ox(), tile.oy(), tile.oz())) {
            out.add(tile.id() + " is placed at " + chosen.originText() + " but the tile belongs at "
                    + tile.originText() + ". Bedrock still shows it at " + tile.originText()
                    + " - check the placement in Litematica.");
        }
        if (!chosen.isUnrotated()) {
            out.add(tile.id() + " is rotated/mirrored (" + chosen.rotation() + "/" + chosen.mirror()
                    + "). The Bedrock hologram is always unrotated.");
        }
        if (!Objects.equals(chosen.dimension(), tile.dimension())) {
            out.add(tile.id() + " is placed in " + chosen.dimension() + " but tiles.json says "
                    + tile.dimension() + ".");
        }
        if (group.size() > 1) {
            out.add(tile.id() + " is shared " + group.size() + " times; treating it as one. Remove the extras in View Syncmatics.");
        }
        return out;
    }
}
