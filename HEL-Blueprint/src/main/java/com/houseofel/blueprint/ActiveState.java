package com.houseofel.blueprint;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;

/**
 * plugins/HEL-Blueprint/active.json - the contract with the HEL-BlueprintExt Geyser extension:
 * {"tile": id|null, "pack": filename|null, "packUuid": uuid|null, "carrierUuid": uuid|null, "since": iso}
 */
record ActiveState(String tile, String pack, String packUuid, String carrierUuid, String since) {

    private static final Gson GSON = new GsonBuilder().serializeNulls().setPrettyPrinting().create();

    static ActiveState none(Instant now) {
        return new ActiveState(null, null, null, null, now.toString());
    }

    static ActiveState of(Tile tile, String carrierUuid, Instant since) {
        return new ActiveState(tile.id(), tile.pack(), tile.packUuid(), carrierUuid, since.toString());
    }

    ActiveState withCarrier(String uuid) {
        return new ActiveState(tile, pack, packUuid, uuid, since);
    }

    String toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("tile", tile);
        o.addProperty("pack", pack);
        o.addProperty("packUuid", packUuid);
        o.addProperty("carrierUuid", carrierUuid);
        o.addProperty("since", since);
        return GSON.toJson(o) + "\n";
    }

    static ActiveState fromJson(String json) {
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        return new ActiveState(str(o, "tile"), str(o, "pack"), str(o, "packUuid"), str(o, "carrierUuid"), str(o, "since"));
    }

    private static String str(JsonObject o, String key) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : null;
    }

    /** Readers never see a half-written file: write a temp file next to it, then move it over. */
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

    static ActiveState read(Path file) throws IOException {
        return fromJson(Files.readString(file, StandardCharsets.UTF_8));
    }
}
