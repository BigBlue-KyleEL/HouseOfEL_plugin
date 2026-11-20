package com.houseofel.blueprint;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * plugins/HEL-Blueprint/active.json - the contract with the HEL-BlueprintExt Geyser extension:
 * {"tiles": [{"tile": id, "pack": filename|null, "packUuid": uuid|null, "carrierUuid": uuid|null, "since": iso,
 *              "slot": int}, ...],
 *  "updated": iso}
 *
 * "slot" picks which of the extension's pooled Bedrock entities (houseofel:blueprint_&lt;slot&gt;) draws the tile, so two
 * tiles' packs never define the same client entity or HoloPrint ids. A tile keeps its slot while it is active (and
 * across restarts); {@link #withSlots} gives new tiles the lowest free one and leaves out tiles the pool can't fit.
 *
 * Before multi-tile (2026-11) the file held one tile at the top level ({"tile": ..., "pack": ...}); {@link #fromJson}
 * still reads that once so a restart right after the upgrade keeps the tile's "since".
 */
record ActiveState(List<Entry> tiles) {

    /** One active tile. */
    record Entry(String tile, String pack, String packUuid, String carrierUuid, String since, Integer slot) {

        static Entry of(Tile tile, String carrierUuid, Instant since, Integer slot) {
            return new Entry(tile.id(), tile.pack(), tile.packUuid(), carrierUuid, since.toString(), slot);
        }

        Entry withCarrier(String uuid) {
            return new Entry(tile, pack, packUuid, uuid, since, slot);
        }

        Entry withSlot(Integer s) {
            return new Entry(tile, pack, packUuid, carrierUuid, since, s);
        }
    }

    /** {@link #withSlots} result: the slotted state, and the tiles left out because the pool was full. */
    record Slotted(ActiveState state, List<String> skipped) {
    }

    private static final Gson GSON = new GsonBuilder().serializeNulls().setPrettyPrinting().create();

    static final ActiveState NONE = new ActiveState(List.of());

    ActiveState {
        tiles = List.copyOf(tiles);
    }

    Entry entry(String tileId) {
        for (Entry e : tiles) {
            if (e.tile().equals(tileId)) {
                return e;
            }
        }
        return null;
    }

    /** Adds the entry, or replaces the one for the same tile in place. */
    ActiveState with(Entry entry) {
        List<Entry> out = new ArrayList<>(tiles);
        for (int i = 0; i < out.size(); i++) {
            if (out.get(i).tile().equals(entry.tile())) {
                out.set(i, entry);
                return new ActiveState(out);
            }
        }
        out.add(entry);
        return new ActiveState(out);
    }

    ActiveState without(String tileId) {
        return new ActiveState(tiles.stream().filter(e -> !e.tile().equals(tileId)).toList());
    }

    /** Same tiles, every carrier forgotten (shutdown: the carriers are gone but a restart restores the tiles). */
    ActiveState withoutCarriers() {
        return new ActiveState(tiles.stream().map(e -> e.withCarrier(null)).toList());
    }

    /**
     * Every entry gets a slot in [0, poolSize): entries that already have a valid, unique one keep it (in list order),
     * the rest get the lowest free slot. Entries with no free slot are left out (and named in skipped).
     */
    Slotted withSlots(int poolSize) {
        Set<Integer> used = new HashSet<>();
        List<Entry> kept = new ArrayList<>(tiles.size());
        for (Entry e : tiles) {
            Integer s = e.slot();
            kept.add(s != null && s >= 0 && s < poolSize && used.add(s) ? e : e.withSlot(null));
        }
        List<Entry> out = new ArrayList<>(kept.size());
        List<String> skipped = new ArrayList<>();
        for (Entry e : kept) {
            if (e.slot() != null) {
                out.add(e);
                continue;
            }
            int free = 0;
            while (free < poolSize && used.contains(free)) {
                free++;
            }
            if (free >= poolSize) {
                skipped.add(e.tile());
                continue;
            }
            used.add(free);
            out.add(e.withSlot(free));
        }
        return new Slotted(new ActiveState(out), skipped);
    }

    boolean isEmpty() {
        return tiles.isEmpty();
    }

    String toJson(Instant updated) {
        JsonArray list = new JsonArray();
        for (Entry e : tiles) {
            JsonObject o = new JsonObject();
            o.addProperty("tile", e.tile());
            o.addProperty("pack", e.pack());
            o.addProperty("packUuid", e.packUuid());
            o.addProperty("carrierUuid", e.carrierUuid());
            o.addProperty("since", e.since());
            o.addProperty("slot", e.slot());
            list.add(o);
        }
        JsonObject root = new JsonObject();
        root.add("tiles", list);
        root.addProperty("updated", updated.toString());
        return GSON.toJson(root) + "\n";
    }

    /** Reads the current list format, or the old single-tile one. */
    static ActiveState fromJson(String json) {
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        List<Entry> out = new ArrayList<>();
        if (o.has("tiles") && o.get("tiles").isJsonArray()) {
            for (JsonElement el : o.getAsJsonArray("tiles")) {
                if (el.isJsonObject()) {
                    Entry e = entry(el.getAsJsonObject());
                    if (e != null && out.stream().noneMatch(x -> x.tile().equals(e.tile()))) {
                        out.add(e);
                    }
                }
            }
        } else {
            Entry e = entry(o);   // old format: one tile, or "tile": null for none
            if (e != null) {
                out.add(e);
            }
        }
        return new ActiveState(out);
    }

    private static Entry entry(JsonObject o) {
        String tile = str(o, "tile");
        return tile == null ? null
                : new Entry(tile, str(o, "pack"), str(o, "packUuid"), str(o, "carrierUuid"), str(o, "since"), slot(o));
    }

    private static Integer slot(JsonObject o) {
        JsonElement e = o.get("slot");
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) {
            return null;
        }
        double d = e.getAsDouble();
        return d == Math.rint(d) && d >= 0 && d <= Integer.MAX_VALUE ? (int) d : null;
    }

    private static String str(JsonObject o, String key) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : null;
    }

    /** Readers never see a half-written file: write a temp file next to it, then move it over. */
    void write(Path file) throws IOException {
        write(file, Instant.now());
    }

    void write(Path file, Instant updated) throws IOException {
        Objects.requireNonNull(file);
        Files.createDirectories(file.getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(tmp, toJson(updated), StandardCharsets.UTF_8);
        try {
            Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    static ActiveState read(Path file) throws IOException {
        return fromJson(Files.readString(file, StandardCharsets.UTF_8));
    }
}
