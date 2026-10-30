package com.houseofel.blueprint;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * plugins/HEL-Blueprint/views.json - each Bedrock builder's hologram settings, the second half of the
 * contract with the HEL-BlueprintExt Geyser extension (active.json is the first):
 * {"players": {"<java uuid>": {"layer": 5, "mode": "all"|"single"|"up_to", "opacity": 0..6, "visible": true}}}
 *
 * Kept across restarts and tile changes. Players on the default view aren't written.
 */
final class ViewStore {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Map<UUID, BlueprintView> views = new TreeMap<>();

    BlueprintView get(UUID player) {
        return views.getOrDefault(player, BlueprintView.DEFAULT);
    }

    void put(UUID player, BlueprintView view) {
        if (BlueprintView.DEFAULT.equals(view)) {
            views.remove(player);
        } else {
            views.put(player, view);
        }
    }

    int size() {
        return views.size();
    }

    String toJson() {
        JsonObject players = new JsonObject();
        for (Map.Entry<UUID, BlueprintView> e : views.entrySet()) {
            BlueprintView v = e.getValue();
            JsonObject o = new JsonObject();
            o.addProperty("layer", v.layer());
            o.addProperty("mode", v.mode().json);
            o.addProperty("opacity", v.opacity());
            o.addProperty("visible", v.visible());
            players.add(e.getKey().toString(), o);
        }
        JsonObject root = new JsonObject();
        root.add("players", players);
        return GSON.toJson(root) + "\n";
    }

    static ViewStore fromJson(String json) {
        ViewStore store = new ViewStore();
        JsonElement players = JsonParser.parseString(json).getAsJsonObject().get("players");
        if (players == null || !players.isJsonObject()) {
            return store;
        }
        for (Map.Entry<String, JsonElement> e : players.getAsJsonObject().entrySet()) {
            try {
                JsonObject o = e.getValue().getAsJsonObject();
                BlueprintView d = BlueprintView.DEFAULT;
                store.put(UUID.fromString(e.getKey()), new BlueprintView(
                        Math.max(0, o.has("layer") ? o.get("layer").getAsInt() : d.layer()),
                        o.has("mode") ? BlueprintView.Mode.fromJson(o.get("mode").getAsString()) : d.mode(),
                        Math.max(0, Math.min(BlueprintView.MAX_OPACITY, o.has("opacity") ? o.get("opacity").getAsInt() : d.opacity())),
                        o.has("visible") ? o.get("visible").getAsBoolean() : d.visible()));
            } catch (RuntimeException ignored) {
                // one bad entry (hand edit) shouldn't lose everyone else's view
            }
        }
        return store;
    }

    /** Same atomic write as active.json, so the extension never reads half a file. */
    void write(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(tmp, toJson(), StandardCharsets.UTF_8);
        try {
            Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    static ViewStore read(Path file) throws IOException {
        return Files.exists(file) ? fromJson(Files.readString(file, StandardCharsets.UTF_8)) : new ViewStore();
    }
}
