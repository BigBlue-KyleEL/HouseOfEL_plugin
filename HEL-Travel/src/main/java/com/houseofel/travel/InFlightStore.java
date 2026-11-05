package com.houseofel.travel;

import com.houseofel.travel.logic.InFlightRecord;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * plugins/HEL-Travel/inflight/&lt;uuid&gt;.properties: one marker per player mid-swoop. Written synchronously
 * (a few hundred bytes) the moment a waystone teleport is intercepted, deleted when the swoop ends cleanly.
 */
final class InFlightStore {
    private final Path dir;
    private final Logger log;

    InFlightStore(Path dataFolder, Logger log) {
        this.dir = dataFolder.resolve("inflight");
        this.log = log;
    }

    void write(InFlightRecord r) {
        try {
            Files.createDirectories(dir);
            Path tmp = dir.resolve(r.player() + ".tmp");
            Files.writeString(tmp, r.serialize(), StandardCharsets.UTF_8);
            Files.move(tmp, file(r.player()), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            log.log(Level.WARNING, "Could not write the in-flight marker for " + r.player(), e);
        }
    }

    InFlightRecord read(UUID id) {
        Path f = file(id);
        if (!Files.isRegularFile(f)) return null;
        try {
            InFlightRecord r = InFlightRecord.parse(Files.readString(f, StandardCharsets.UTF_8));
            if (r == null) log.warning("Unreadable in-flight marker " + f.getFileName() + "; ignoring it.");
            return r;
        } catch (IOException e) {
            log.log(Level.WARNING, "Could not read the in-flight marker for " + id, e);
            return null;
        }
    }

    boolean has(UUID id) {
        return Files.isRegularFile(file(id));
    }

    void delete(UUID id) {
        try {
            Files.deleteIfExists(file(id));
        } catch (IOException e) {
            log.log(Level.WARNING, "Could not delete the in-flight marker for " + id, e);
        }
    }

    List<UUID> all() {
        List<UUID> out = new ArrayList<>();
        if (!Files.isDirectory(dir)) return out;
        try (var s = Files.list(dir)) {
            s.forEach(p -> {
                String n = p.getFileName().toString();
                if (!n.endsWith(".properties")) return;
                try {
                    out.add(UUID.fromString(n.substring(0, n.length() - ".properties".length())));
                } catch (IllegalArgumentException ignored) {
                    // not ours
                }
            });
        } catch (IOException e) {
            log.log(Level.WARNING, "Could not list in-flight markers", e);
        }
        return out;
    }

    private Path file(UUID id) {
        return dir.resolve(id + ".properties");
    }
}
