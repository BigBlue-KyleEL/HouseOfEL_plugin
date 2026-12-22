package com.houseofel.blueprint;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.IntPredicate;
import java.util.function.Predicate;

/**
 * One tappable marker per active blueprint, so a Bedrock player can pick which build a menu changes when several
 * are close together. Tapping or hitting a marker opens the hologram menu for that marker's build.
 *
 * <p>The bookkeeping lives here, away from Bukkit, so it can be tested: which tile each marker belongs to, when a
 * marker is (re)spawned or removed, who it is hidden from, and tidying up leftovers. {@link Backend} does the entity
 * work ({@link MarkerEntities}: a small, visible, named, non-persistent armour stand, so Bedrock players have a hitbox
 * to tap).
 */
final class BlueprintMarkers {

    /**
     * Where and what a tile's marker should be: the block column at the share's placement origin. y is the placement's
     * own y, used only when the column has no solid block; the backend stands the marker on the ground (groundY).
     */
    record Spec(String tile, String name, String world, double x, double y, double z) {
    }

    /** An online player, and whether they get the marker of a tile (by id): never on Java, see also {@link SkipRule}. */
    record Viewer(UUID id, Predicate<String> sees) {
    }

    interface Backend {
        /** Spawns a marker for this spec and returns its entity UUID (null when the world isn't loaded). */
        UUID spawn(Spec spec);

        boolean alive(UUID marker);

        void remove(UUID marker);

        /** Hide this marker from this player (Java players never see markers). */
        void hide(UUID viewer, UUID marker);

        /** Tagged marker entities that exist right now (leftovers from a crash or reload are among them). */
        Collection<UUID> tagged();
    }

    private record Live(Spec spec, UUID entity) {
    }

    private final Backend backend;
    /** Tile id -> its marker. */
    private final Map<String, Live> markers = new LinkedHashMap<>();
    /** Marker entity -> tile id (tap routing). */
    private final Map<UUID, String> byEntity = new HashMap<>();

    BlueprintMarkers(Backend backend) {
        this.backend = backend;
    }

    /** On enable: remove every tagged marker we don't know about (a plugin reload, or a crash before cleanup). */
    int removeLeftovers() {
        int n = 0;
        for (UUID e : List.copyOf(backend.tagged())) {
            if (!byEntity.containsKey(e)) {
                backend.remove(e);
                n++;
            }
        }
        return n;
    }

    /**
     * Makes the markers match the wanted specs (tile id -> spec): markers of ended tiles go, a tile whose spec
     * changed (moved, renamed) or whose marker died gets a fresh one, which is hidden from every online player who doesn't get it.
     */
    void reconcile(Map<String, Spec> wanted, Collection<Viewer> online) {
        for (String tile : List.copyOf(markers.keySet())) {
            Live m = markers.get(tile);
            Spec want = wanted.get(tile);
            if (want == null || !sameSpot(want, m.spec()) || !backend.alive(m.entity())) {
                drop(tile);
            }
        }
        for (Map.Entry<String, Spec> w : wanted.entrySet()) {
            if (markers.containsKey(w.getKey())) {
                continue;
            }
            UUID e = backend.spawn(w.getValue());
            if (e == null) {
                continue;
            }
            markers.put(w.getKey(), new Live(w.getValue(), e));
            byEntity.put(e, w.getKey());
            for (Viewer v : online) {
                if (!v.sees().test(w.getKey())) {
                    backend.hide(v.id(), e);
                }
            }
        }
    }

    /**
     * A wanted spec only differs from the live one in ways that need a respawn when the tile, name, world or
     * x/z changed. Its y comes from the ground and is only picked at spawn, so building around the origin doesn't
     * keep moving the marker.
     */
    private static boolean sameSpot(Spec a, Spec b) {
        return a.tile().equals(b.tile()) && Objects.equals(a.name(), b.name()) && Objects.equals(a.world(), b.world())
                && a.x() == b.x() && a.z() == b.z();
    }

    /** A player joined: the markers they don't get are hidden (all of them for Java players). */
    void joined(Viewer v) {
        for (Map.Entry<String, Live> m : markers.entrySet()) {
            if (!v.sees().test(m.getKey())) {
                backend.hide(v.id(), m.getValue().entity());
            }
        }
    }

    /** The tile whose marker this entity is, or null. */
    String tileOf(UUID entity) {
        return entity == null ? null : byEntity.get(entity);
    }

    boolean isMarker(UUID entity) {
        return tileOf(entity) != null;
    }

    UUID markerOf(String tile) {
        Live m = markers.get(tile);
        return m == null ? null : m.entity();
    }

    Spec specOf(String tile) {
        Live m = markers.get(tile);
        return m == null ? null : m.spec();
    }

    int size() {
        return markers.size();
    }

    void removeAll() {
        for (String tile : List.copyOf(markers.keySet())) {
            drop(tile);
        }
    }

    private void drop(String tile) {
        Live m = markers.remove(tile);
        if (m != null) {
            byEntity.remove(m.entity());
            backend.remove(m.entity());
        }
    }

    /**
     * The y a marker at this column stands at: one above the highest solid block in [minY, maxY], scanning down from
     * the top (so it sits on top of whatever is built there, never inside it). With no solid block in the column,
     * it stands at fallbackY.
     */
    static int groundY(IntPredicate solidAt, int minY, int maxY, int fallbackY) {
        for (int y = maxY; y >= minY; y--) {
            if (solidAt.test(y)) {
                return y + 1;
            }
        }
        return fallbackY;
    }
}
