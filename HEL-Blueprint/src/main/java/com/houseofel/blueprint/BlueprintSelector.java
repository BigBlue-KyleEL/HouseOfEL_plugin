package com.houseofel.blueprint;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Decides which tiles are active from the current placements. Pure logic, main thread only.
 *
 * <ul>
 *   <li>A placement belongs to a tile when its display_name equals the tile id. Others are ignored.</li>
 *   <li>Every shared tile is active at the same time. Several placements of the same tile count as one.</li>
 *   <li>A tile ends when its last placement disappears, when it leaves tiles.json, or on {@link #dismiss}.</li>
 *   <li>The catalog is passed on every update, so a tiles.json reload that adds an already-shared tile
 *       activates it on the next update, and one that changes a tile's box/pack reports it as redefined.</li>
 * </ul>
 */
final class BlueprintSelector {

    /** One active tile and the placement it follows. */
    record Active(Tile tile, Placement placement) {
    }

    /**
     * What changed in one {@link #update}.
     *
     * @param started    tiles that became active (in share order)
     * @param ended      ids of tiles that stopped being active
     * @param redefined  still-active tiles whose tiles.json entry changed (carrier must be respawned)
     * @param moved      still-active tiles whose chosen placement moved/rotated/changed dimension
     * @param warnings   tile id -> fresh warnings, for started, redefined and moved tiles
     * @param duplicates tile id -> number of extra placements of it
     */
    record Decision(List<Tile> started, List<String> ended, List<Tile> redefined, List<Tile> moved,
                    Map<String, List<String>> warnings, List<String> ignoredNames, Map<String, Integer> duplicates) {

        boolean changed() {
            return !started.isEmpty() || !ended.isEmpty() || !redefined.isEmpty() || !moved.isEmpty();
        }
    }

    private final Map<String, Active> active = new LinkedHashMap<>();
    private final Set<String> dismissed = new HashSet<>();
    private List<Placement> lastPlacements = List.of();

    Collection<Active> active() {
        return active.values();
    }

    Active active(String tileId) {
        return tileId == null ? null : active.get(tileId);
    }

    boolean isActive(String tileId) {
        return tileId != null && active.containsKey(tileId);
    }

    /** /blueprint clear: drop these tiles until they are unshared and shared again (or until reload). */
    void dismiss(Collection<String> tileIds) {
        dismissed.addAll(tileIds);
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
        dismissed.retainAll(byTile.keySet());

        List<String> ended = new ArrayList<>();
        for (String id : active.keySet()) {
            if (!byTile.containsKey(id) || dismissed.contains(id)) {
                ended.add(id);
            }
        }
        ended.forEach(active::remove);

        List<Tile> started = new ArrayList<>();
        List<Tile> redefined = new ArrayList<>();
        List<Tile> moved = new ArrayList<>();
        Map<String, List<String>> warnings = new LinkedHashMap<>();
        Map<String, Integer> duplicates = new LinkedHashMap<>();
        for (Map.Entry<String, List<Placement>> e : byTile.entrySet()) {
            String id = e.getKey();
            if (dismissed.contains(id)) {
                continue;
            }
            Tile tile = catalog.get(id);
            List<Placement> group = e.getValue();
            Placement chosen = pick(tile, group);
            if (group.size() > 1) {
                duplicates.put(id, group.size() - 1);
            }
            Active before = active.get(id);
            boolean fresh = false;
            if (before == null) {
                started.add(tile);
                fresh = true;
            } else if (!before.tile().equals(tile)) {
                redefined.add(tile);
                fresh = true;
            } else if (!samePlace(before.placement(), chosen)) {
                moved.add(tile);
                fresh = true;
            }
            List<String> w = fresh ? warnings(tile, group, chosen) : List.of();
            if (!w.isEmpty()) {
                warnings.put(id, w);
            }
            active.put(id, new Active(tile, chosen));
        }
        return new Decision(List.copyOf(started), List.copyOf(ended), List.copyOf(redefined), List.copyOf(moved),
                warnings, List.copyOf(ignored), duplicates);
    }

    /** Prefer a duplicate that sits where the tile expects it. */
    private static Placement pick(Tile tile, List<Placement> group) {
        for (Placement p : group) {
            if (fits(tile, p)) {
                return p;
            }
        }
        return group.getFirst();
    }

    /**
     * Whether a placement sits where its tile expects. tiles.json holds the tile's box (min corner + size) as built.
     * Unrotated, the placement origin is that min corner. Rotated or mirrored (share-sync bakes the placement into the
     * build since 2026-11-20), the origin is the corner the build was turned around, which can be any corner of the
     * box; so any corner fits.
     */
    static boolean fits(Tile tile, Placement p) {
        if (p.isUnrotated()) {
            return p.hasOrigin(tile.ox(), tile.oy(), tile.oz());
        }
        return (p.x() == tile.ox() || p.x() == tile.ox() + tile.sx() - 1)
                && (p.y() == tile.oy() || p.y() == tile.oy() + tile.sy() - 1)
                && (p.z() == tile.oz() || p.z() == tile.oz() + tile.sz() - 1);
    }

    private static boolean samePlace(Placement a, Placement b) {
        return a != null && a.x() == b.x() && a.y() == b.y() && a.z() == b.z()
                && Objects.equals(a.dimension(), b.dimension())
                && Objects.equals(a.rotation(), b.rotation()) && Objects.equals(a.mirror(), b.mirror());
    }

    static List<String> warnings(Tile tile, List<Placement> group, Placement chosen) {
        List<String> out = new ArrayList<>();
        if (!fits(tile, chosen)) {
            out.add(tile.id() + " is placed at " + chosen.originText()
                    + (chosen.isUnrotated() ? "" : " (" + chosen.rotation() + "/" + chosen.mirror() + ")")
                    + " but the tile belongs at " + tile.originText() + ". Bedrock still shows it at " + tile.originText()
                    + " - check the placement in Litematica.");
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
