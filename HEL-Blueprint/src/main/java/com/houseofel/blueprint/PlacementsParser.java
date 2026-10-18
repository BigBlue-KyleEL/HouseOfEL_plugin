package com.houseofel.blueprint;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads SyncmaticaPaper 0.2.0's placements.json:
 * {"placements": [{"id", "hash", "file_name", "display_name", "owner": {"uuid", "name"},
 *   "origin": {"position": [x, y, z], "dimension"}, "rotation", "mirror", ...}]}
 *
 * A file that doesn't parse (SyncmaticaPaper mid-write, empty, truncated) is reported as
 * {@link Result#ok()} == false so the caller keeps its previous state and tries again.
 * Single entries that are malformed are skipped; the rest still count.
 */
final class PlacementsParser {

    record Result(boolean ok, List<Placement> placements, int skipped, String error) {
        static Result failed(String error) {
            return new Result(false, List.of(), 0, error);
        }
    }

    private PlacementsParser() {
    }

    static Result parse(String json) {
        if (json == null || json.isBlank()) {
            return Result.failed("file is empty");
        }
        JsonElement root;
        try {
            root = JsonParser.parseString(json);
        } catch (JsonParseException | IllegalStateException e) {
            return Result.failed("not valid JSON (" + e.getMessage() + ")");
        }
        if (!root.isJsonObject()) {
            return Result.failed("top level is not an object");
        }
        JsonElement list = root.getAsJsonObject().get("placements");
        if (list == null || list.isJsonNull()) {
            return new Result(true, List.of(), 0, null);
        }
        if (!list.isJsonArray()) {
            return Result.failed("\"placements\" is not a list");
        }
        List<Placement> out = new ArrayList<>();
        int skipped = 0;
        for (JsonElement element : (JsonArray) list) {
            Placement p = element.isJsonObject() ? entry(element.getAsJsonObject()) : null;
            if (p == null) {
                skipped++;
            } else {
                out.add(p);
            }
        }
        return new Result(true, List.copyOf(out), skipped, null);
    }

    private static Placement entry(JsonObject o) {
        String displayName = string(o, "display_name");
        JsonObject origin = o.has("origin") && o.get("origin").isJsonObject() ? o.getAsJsonObject("origin") : null;
        if (displayName == null || origin == null || !origin.has("position") || !origin.get("position").isJsonArray()) {
            return null;
        }
        JsonArray pos = origin.getAsJsonArray("position");
        if (pos.size() != 3) {
            return null;
        }
        int[] xyz = new int[3];
        try {
            for (int i = 0; i < 3; i++) {
                xyz[i] = pos.get(i).getAsInt();
            }
        } catch (RuntimeException e) {
            return null;
        }
        String dimension = string(origin, "dimension");
        JsonObject owner = o.has("owner") && o.get("owner").isJsonObject() ? o.getAsJsonObject("owner") : null;
        return new Placement(
                string(o, "id"), displayName, string(o, "file_name"),
                xyz[0], xyz[1], xyz[2],
                dimension == null ? "minecraft:overworld" : dimension,
                orNone(string(o, "rotation")), orNone(string(o, "mirror")),
                owner == null ? null : string(owner, "uuid"),
                owner == null ? null : string(owner, "name"));
    }

    private static String orNone(String s) {
        return s == null ? "NONE" : s;
    }

    private static String string(JsonObject o, String key) {
        JsonElement e = o.get(key);
        if (e == null || !e.isJsonPrimitive()) {
            return null;
        }
        return e.getAsString();
    }
}
