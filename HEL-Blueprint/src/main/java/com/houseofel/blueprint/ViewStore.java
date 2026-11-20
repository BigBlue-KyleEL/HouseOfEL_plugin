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
 * {"players": {"<java uuid>": {"layer": 5, "mode": "all"|"single"|"up_to", "opacity": 0..6, "visible": true,
 *                               "tiles": {"<tile id>": {"layer": .., "mode": .., "opacity": .., "visible": ..}}}}}
 *
 * The top-level fields are the player's base view: what every tile shows until the player changes that tile
 * (and the whole view from before multi-tile, 2026-11). "tiles" holds per-tile views and is left out when empty.
 * Kept across restarts and tile changes. Players on the default view with no tile views aren't written.
 * "wrongBlocks": false (written only when off; missing = on) is the plugin's own wrong-block outline switch, per
 * view; the extension ignores it.
 */
final class ViewStore {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** One player's base view plus their per-tile views. */
    record PlayerViews(BlueprintView base, Map<String, BlueprintView> tiles) {
        static final PlayerViews EMPTY = new PlayerViews(BlueprintView.DEFAULT, Map.of());

        BlueprintView of(String tileId) {
            BlueprintView v = tileId == null ? null : tiles.get(tileId);
            return v == null ? base : v;
        }

        boolean isEmpty() {
            return BlueprintView.DEFAULT.equals(base) && tiles.isEmpty();
        }
    }

    private final Map<UUID, PlayerViews> views = new TreeMap<>();

    /** The player's base view. */
    BlueprintView get(UUID player) {
        return get(player, null);
    }

    /** The player's view of this tile (their base view when they never changed it); null tile = the base view. */
    BlueprintView get(UUID player, String tileId) {
        return views.getOrDefault(player, PlayerViews.EMPTY).of(tileId);
    }

    /** Sets the base view. */
    void put(UUID player, BlueprintView view) {
        put(player, null, view);
    }

    /** Sets the player's view of one tile; null tile = the base view (used when no tile is active). */
    void put(UUID player, String tileId, BlueprintView view) {
        PlayerViews pv = views.getOrDefault(player, PlayerViews.EMPTY);
        Map<String, BlueprintView> tiles = new TreeMap<>(pv.tiles());
        BlueprintView base = pv.base();
        if (tileId == null) {
            base = view;
        } else if (view.equals(base)) {
            tiles.remove(tileId);
        } else {
            tiles.put(tileId, view);
        }
        PlayerViews next = new PlayerViews(base, Map.copyOf(tiles));
        if (next.isEmpty()) {
            views.remove(player);
        } else {
            views.put(player, next);
        }
    }

    int size() {
        return views.size();
    }

    private static JsonObject json(BlueprintView v) {
        JsonObject o = new JsonObject();
        o.addProperty("layer", v.layer());
        o.addProperty("mode", v.mode().json);
        o.addProperty("opacity", v.opacity());
        o.addProperty("visible", v.visible());
        if (!v.wrongBlocks()) {
            o.addProperty("wrongBlocks", false);   // only when off, so the default file stays exactly as before
        }
        return o;
    }

    String toJson() {
        JsonObject players = new JsonObject();
        for (Map.Entry<UUID, PlayerViews> e : views.entrySet()) {
            JsonObject o = json(e.getValue().base());
            if (!e.getValue().tiles().isEmpty()) {
                JsonObject tiles = new JsonObject();
                new TreeMap<>(e.getValue().tiles()).forEach((id, v) -> tiles.add(id, json(v)));
                o.add("tiles", tiles);
            }
            players.add(e.getKey().toString(), o);
        }
        JsonObject root = new JsonObject();
        root.add("players", players);
        return GSON.toJson(root) + "\n";
    }

    private static BlueprintView view(JsonObject o, BlueprintView d) {
        return new BlueprintView(
                Math.max(0, o.has("layer") ? o.get("layer").getAsInt() : d.layer()),
                o.has("mode") ? BlueprintView.Mode.fromJson(o.get("mode").getAsString()) : d.mode(),
                Math.max(0, Math.min(BlueprintView.MAX_OPACITY, o.has("opacity") ? o.get("opacity").getAsInt() : d.opacity())),
                o.has("visible") ? o.get("visible").getAsBoolean() : d.visible(),
                !o.has("wrongBlocks") || o.get("wrongBlocks").getAsBoolean());   // missing = on (it's only written when off)
    }

    static ViewStore fromJson(String json) {
        ViewStore store = new ViewStore();
        JsonElement players = JsonParser.parseString(json).getAsJsonObject().get("players");
        if (players == null || !players.isJsonObject()) {
            return store;
        }
        for (Map.Entry<String, JsonElement> e : players.getAsJsonObject().entrySet()) {
            try {
                UUID player = UUID.fromString(e.getKey());
                JsonObject o = e.getValue().getAsJsonObject();
                BlueprintView base = view(o, BlueprintView.DEFAULT);
                store.put(player, base);
                JsonElement tiles = o.get("tiles");
                if (tiles != null && tiles.isJsonObject()) {
                    for (Map.Entry<String, JsonElement> t : tiles.getAsJsonObject().entrySet()) {
                        try {
                            store.put(player, t.getKey(), view(t.getValue().getAsJsonObject(), base));
                        } catch (RuntimeException ignored) {
                            // one bad tile entry keeps the rest
                        }
                    }
                }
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
