package com.houseofel.blueprintext;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Reads plugins/HEL-Blueprint/views.json, written by the HEL-Blueprint Paper plugin: each Bedrock
 * builder's own hologram settings (HoloPrint track step J).
 * {"players": {"<java uuid>": {"layer": 5, "mode": "all"|"single"|"up_to", "opacity": 0..6, "visible": true,
 *                              "tiles": {"<tile id>": {"layer": .., "mode": .., "opacity": .., "visible": ..}}}}}
 * The top-level fields are the player's base view, used for every tile without its own entry under "tiles"
 * (and the whole file before multi-tile). A tile entry's missing fields fall back to the base view.
 *
 * Same caching as {@link ActiveFile}: re-parsed only when the file's mtime or size changes. A file that
 * can't be read keeps the last good views (the plugin writes it atomically, so that is a hand edit).
 */
final class ViewsFile {

    static final int MAX_LAYER = 383;
    static final int MAX_OPACITY = 6;

    /** Property values as the pack reads them. mode: 0 all, 1 only this layer, 2 this layer and below. */
    record View(int layer, int mode, int opacity, boolean visible) {
        /** HoloPrint's own defaults: all layers, 80% opacity, shown. */
        static final View DEFAULT = new View(0, 0, 4, true);
    }

    /** One player's base view and per-tile views. */
    record PlayerViews(View base, Map<String, View> tiles) {
        static final PlayerViews DEFAULT = new PlayerViews(View.DEFAULT, Map.of());

        View of(String tile) {
            View v = tile == null ? null : tiles.get(tile);
            return v == null ? base : v;
        }
    }

    private final Supplier<Path> location;
    private Path lastPath;
    private long lastMtime = Long.MIN_VALUE;
    private long lastSize = -1;
    private Map<UUID, PlayerViews> cached = Map.of();
    private String lastProblem;

    ViewsFile(Supplier<Path> location) {
        this.location = location;
    }

    synchronized Map<UUID, PlayerViews> get() {
        Path file = location.get();
        try {
            if (file == null || !Files.isRegularFile(file)) {
                remember(file, Long.MIN_VALUE, -1, Map.of(), null);
                return cached;
            }
            long mtime = Files.getLastModifiedTime(file).toMillis();
            long size = Files.size(file);
            if (file.equals(lastPath) && mtime == lastMtime && size == lastSize) {
                return cached;
            }
            remember(file, mtime, size, parse(Files.readString(file, StandardCharsets.UTF_8)), null);
        } catch (IOException | RuntimeException e) {
            // keep the previous views; retry once the file changes again
            lastProblem = "unreadable: " + e.getMessage();
        }
        return cached;
    }

    /** This player's view of this tile. */
    View of(UUID player, String tile) {
        return get().getOrDefault(player, PlayerViews.DEFAULT).of(tile);
    }

    synchronized String problem() {
        return lastProblem;
    }

    private void remember(Path path, long mtime, long size, Map<UUID, PlayerViews> views, String problem) {
        lastPath = path;
        lastMtime = mtime;
        lastSize = size;
        cached = views;
        lastProblem = problem;
    }

    static Map<UUID, PlayerViews> parse(String json) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        JsonElement players = root.get("players");
        Map<UUID, PlayerViews> out = new HashMap<>();
        if (players == null || !players.isJsonObject()) {
            return Map.copyOf(out);
        }
        for (Map.Entry<String, JsonElement> e : players.getAsJsonObject().entrySet()) {
            UUID uuid;
            try {
                uuid = UUID.fromString(e.getKey());
            } catch (IllegalArgumentException ignored) {
                continue;
            }
            if (!e.getValue().isJsonObject()) {
                continue;
            }
            JsonObject v = e.getValue().getAsJsonObject();
            View base = view(v, View.DEFAULT);
            Map<String, View> tiles = new HashMap<>();
            JsonElement t = v.get("tiles");
            if (t != null && t.isJsonObject()) {
                for (Map.Entry<String, JsonElement> te : t.getAsJsonObject().entrySet()) {
                    if (te.getValue().isJsonObject()) {
                        tiles.put(te.getKey(), view(te.getValue().getAsJsonObject(), base));
                    }
                }
            }
            out.put(uuid, new PlayerViews(base, Map.copyOf(tiles)));
        }
        return Map.copyOf(out);
    }

    private static View view(JsonObject v, View fallback) {
        JsonElement m = v.get("mode");
        return new View(
                clamp(intOr(v, "layer", fallback.layer()), 0, MAX_LAYER),
                m == null || m.isJsonNull() ? fallback.mode() : mode(m),
                clamp(intOr(v, "opacity", fallback.opacity()), 0, MAX_OPACITY),
                boolOr(v, "visible", fallback.visible()));
    }

    private static int mode(JsonElement e) {
        try {
            return switch (e.getAsString()) {
                case "single" -> 1;
                case "up_to" -> 2;
                default -> 0;
            };
        } catch (RuntimeException ignored) {
            return 0;
        }
    }

    private static int intOr(JsonObject o, String key, int fallback) {
        JsonElement e = o.get(key);
        try {
            return e == null || e.isJsonNull() ? fallback : e.getAsInt();
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }

    private static boolean boolOr(JsonObject o, String key, boolean fallback) {
        JsonElement e = o.get(key);
        return e == null || e.isJsonNull() || !e.isJsonPrimitive() ? fallback : e.getAsBoolean();
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
