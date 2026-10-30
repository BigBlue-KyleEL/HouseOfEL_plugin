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
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Reads plugins/HEL-Blueprint/views.json, written by the HEL-Blueprint Paper plugin: each Bedrock
 * builder's own hologram settings (HoloPrint track step J).
 * {"players": {"<java uuid>": {"layer": 5, "mode": "all"|"single"|"up_to", "opacity": 0..6, "visible": true}}}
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

    private final Supplier<Path> location;
    private Path lastPath;
    private long lastMtime = Long.MIN_VALUE;
    private long lastSize = -1;
    private Map<UUID, View> cached = Map.of();
    private String lastProblem;

    ViewsFile(Supplier<Path> location) {
        this.location = location;
    }

    synchronized Map<UUID, View> get() {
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

    View of(UUID player) {
        return get().getOrDefault(player, View.DEFAULT);
    }

    synchronized String problem() {
        return lastProblem;
    }

    private void remember(Path path, long mtime, long size, Map<UUID, View> views, String problem) {
        lastPath = path;
        lastMtime = mtime;
        lastSize = size;
        cached = views;
        lastProblem = problem;
    }

    static Map<UUID, View> parse(String json) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        JsonElement players = root.get("players");
        Map<UUID, View> out = new HashMap<>();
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
            View d = View.DEFAULT;
            out.put(uuid, new View(
                    clamp(intOr(v, "layer", d.layer()), 0, MAX_LAYER),
                    mode(v.get("mode")),
                    clamp(intOr(v, "opacity", d.opacity()), 0, MAX_OPACITY),
                    boolOr(v, "visible", d.visible())));
        }
        return Map.copyOf(out);
    }

    /** Players whose view differs from what was last pushed to them (players gone from the file go back to defaults). */
    static Map<UUID, View> changes(Map<UUID, View> current, Map<UUID, View> pushed) {
        Map<UUID, View> out = new HashMap<>();
        for (Map.Entry<UUID, View> e : current.entrySet()) {
            if (!Objects.equals(pushed.get(e.getKey()), e.getValue())) {
                out.put(e.getKey(), e.getValue());
            }
        }
        for (Map.Entry<UUID, View> e : pushed.entrySet()) {
            if (!current.containsKey(e.getKey()) && !View.DEFAULT.equals(e.getValue())) {
                out.put(e.getKey(), View.DEFAULT);
            }
        }
        return out;
    }

    private static int mode(JsonElement e) {
        if (e == null || e.isJsonNull()) {
            return 0;
        }
        return switch (e.getAsString()) {
            case "single" -> 1;
            case "up_to" -> 2;
            default -> 0;
        };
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
