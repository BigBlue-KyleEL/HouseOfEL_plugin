package com.houseofel.blueprint;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * plugins/HEL-Blueprint/tiles.json:
 * {"tiles": {"SnowyIsland_A2_T01": {"origin": [x, y, z], "size": [x, y, z],
 *   "dimension": "minecraft:overworld", "pack": "<file>.mcpack", "packUuid": "<uuid>"}}}
 */
final class TileCatalog {

    static final TileCatalog EMPTY = new TileCatalog(Map.of(), List.of());

    private final Map<String, Tile> tiles;
    private final List<String> problems;

    private TileCatalog(Map<String, Tile> tiles, List<String> problems) {
        this.tiles = tiles;
        this.problems = problems;
    }

    Tile get(String id) {
        return id == null ? null : tiles.get(id);
    }

    int size() {
        return tiles.size();
    }

    Map<String, Tile> tiles() {
        return tiles;
    }

    /** Entries that were skipped, as human-readable lines. */
    List<String> problems() {
        return problems;
    }

    /** @throws IllegalArgumentException when the file as a whole can't be used. */
    static TileCatalog parse(String json) {
        JsonElement root;
        try {
            root = JsonParser.parseString(json == null ? "" : json);
        } catch (JsonParseException | IllegalStateException e) {
            throw new IllegalArgumentException("tiles.json is not valid JSON: " + e.getMessage());
        }
        if (!root.isJsonObject() || !root.getAsJsonObject().has("tiles")
                || !root.getAsJsonObject().get("tiles").isJsonObject()) {
            throw new IllegalArgumentException("tiles.json needs a \"tiles\" object");
        }
        Map<String, Tile> out = new LinkedHashMap<>();
        List<String> problems = new ArrayList<>();
        for (Map.Entry<String, JsonElement> e : root.getAsJsonObject().getAsJsonObject("tiles").entrySet()) {
            String id = e.getKey();
            try {
                JsonObject t = e.getValue().getAsJsonObject();
                int[] origin = triple(t, "origin");
                int[] size = triple(t, "size");
                if (size[0] <= 0 || size[1] <= 0 || size[2] <= 0) {
                    throw new IllegalArgumentException("size must be positive");
                }
                String pack = optString(t, "pack");
                if (pack != null && (pack.contains("/") || pack.contains("\\") || pack.contains(".."))) {
                    throw new IllegalArgumentException("pack must be a plain file name");
                }
                String dimension = optString(t, "dimension");
                out.put(id, new Tile(id, origin[0], origin[1], origin[2], size[0], size[1], size[2],
                        dimension == null ? "minecraft:overworld" : dimension, pack, optString(t, "packUuid")));
            } catch (RuntimeException ex) {
                problems.add(id + ": " + ex.getMessage());
            }
        }
        return new TileCatalog(Collections.unmodifiableMap(out), List.copyOf(problems));
    }

    private static int[] triple(JsonObject o, String key) {
        JsonElement e = o.get(key);
        if (e == null || !e.isJsonArray() || e.getAsJsonArray().size() != 3) {
            throw new IllegalArgumentException("\"" + key + "\" must be [x, y, z]");
        }
        JsonArray a = e.getAsJsonArray();
        return new int[]{a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt()};
    }

    private static String optString(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e == null || e.isJsonNull() ? null : e.getAsString();
    }
}
