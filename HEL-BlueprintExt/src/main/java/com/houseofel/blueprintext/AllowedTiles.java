package com.houseofel.blueprintext;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * config.properties skip-allow-tiles: the only blueprints skipped players ({@link DeviceRule} "skip") still get, always
 * as slim packs. Tile ids as in tiles.json, separated by "|": ids are build names, so they can hold spaces, commas and
 * apostrophes, but not "|" (Windows doesn't allow it in file names). Capitals don't matter. Empty (default) = none.
 */
record AllowedTiles(Set<String> ids) {

    static AllowedTiles parse(String value) {
        Set<String> ids = new LinkedHashSet<>();
        for (String id : (value == null ? "" : value).split("\\|")) {
            if (!id.isBlank()) {
                ids.add(normal(id));
            }
        }
        return new AllowedTiles(ids);
    }

    boolean allows(String tileId) {
        return tileId != null && ids.contains(normal(tileId));
    }

    List<ActiveFile.Tile> of(List<ActiveFile.Tile> tiles) {
        return tiles.stream().filter(t -> allows(t.tile())).toList();
    }

    boolean isEmpty() {
        return ids.isEmpty();
    }

    private static String normal(String id) {
        return id.trim().toLowerCase(Locale.ROOT);
    }
}
