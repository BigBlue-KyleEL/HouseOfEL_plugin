package com.houseofel.blueprintext;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Reads plugins/HEL-Blueprint/active.json, written by the HEL-Blueprint Paper plugin:
 * {"tiles": [{"tile": id, "pack": filename|null, "packUuid": uuid|null, "carrierUuid": uuid|null, "since": iso}, ...]}
 * The pre-multi-tile single-tile format ({"tile": id|null, "pack": ..., ...} at the top level) is still read,
 * as a list of one (or none), so an older plugin keeps working.
 *
 * Re-checked on every call, but only re-parsed when the file's mtime or size changed. A file that
 * can't be read or parsed counts as "no blueprint" (the plugin writes it atomically, so that only
 * happens when it's missing or hand-edited).
 */
final class ActiveFile {

    /** One active tile. */
    record Tile(String tile, String pack, UUID packUuid, UUID carrierUuid) {
        boolean hasPack() {
            return tile != null && pack != null;
        }
    }

    record Snapshot(List<Tile> tiles) {
        static final Snapshot NONE = new Snapshot(List.of());

        Snapshot {
            tiles = List.copyOf(tiles);
        }

        /** The tile whose carrier this is, or null. */
        Tile byCarrier(UUID carrier) {
            if (carrier == null) {
                return null;
            }
            for (Tile t : tiles) {
                if (carrier.equals(t.carrierUuid())) {
                    return t;
                }
            }
            return null;
        }

        /** Tiles with a pack, one per pack file (two tiles naming the same pack only send it once). */
        List<Tile> withPacks() {
            List<Tile> out = new ArrayList<>();
            for (Tile t : tiles) {
                if (t.hasPack() && out.stream().noneMatch(o -> o.pack().equals(t.pack()))) {
                    out.add(t);
                }
            }
            return out;
        }
    }

    private final Supplier<Path> location;
    private Path lastPath;
    private long lastMtime = Long.MIN_VALUE;
    private long lastSize = -1;
    private Snapshot cached = Snapshot.NONE;
    private String lastProblem;

    ActiveFile(Supplier<Path> location) {
        this.location = location;
    }

    synchronized Snapshot get() {
        Path file = location.get();
        try {
            if (file == null || !Files.isRegularFile(file)) {
                remember(file, Long.MIN_VALUE, -1, Snapshot.NONE, file == null ? "HEL-Blueprint folder not found" : "missing: " + file);
                return cached;
            }
            long mtime = Files.getLastModifiedTime(file).toMillis();
            long size = Files.size(file);
            if (file.equals(lastPath) && mtime == lastMtime && size == lastSize) {
                return cached;
            }
            remember(file, mtime, size, parse(Files.readString(file, StandardCharsets.UTF_8)), null);
        } catch (IOException | RuntimeException e) {
            remember(file, Long.MIN_VALUE, -1, Snapshot.NONE, "unreadable: " + e.getMessage());
        }
        return cached;
    }

    /** Last reason the file couldn't be used, or null. */
    synchronized String problem() {
        return lastProblem;
    }

    private void remember(Path path, long mtime, long size, Snapshot snapshot, String problem) {
        lastPath = path;
        lastMtime = mtime;
        lastSize = size;
        cached = snapshot;
        lastProblem = problem;
    }

    static Snapshot parse(String json) {
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        List<Tile> out = new ArrayList<>();
        JsonElement list = o.get("tiles");
        if (list != null && list.isJsonArray()) {
            for (JsonElement e : list.getAsJsonArray()) {
                if (e.isJsonObject()) {
                    Tile t = tile(e.getAsJsonObject());
                    if (t != null && out.stream().noneMatch(x -> Objects.equals(x.tile(), t.tile()))) {
                        out.add(t);
                    }
                }
            }
        } else {
            Tile t = tile(o);   // old single-tile format
            if (t != null) {
                out.add(t);
            }
        }
        return new Snapshot(out);
    }

    private static Tile tile(JsonObject o) {
        String id = str(o, "tile");
        if (id == null) {
            return null;
        }
        String pack = str(o, "pack");
        if (pack != null && (pack.contains("/") || pack.contains("\\") || pack.contains(".."))) {
            pack = null;   // only plain file names inside our packs/ folder
        }
        return new Tile(id, pack, uuid(str(o, "packUuid")), uuid(str(o, "carrierUuid")));
    }

    private static String str(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e == null || e.isJsonNull() ? null : e.getAsString();
    }

    private static UUID uuid(String s) {
        if (s == null) {
            return null;
        }
        try {
            return UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
