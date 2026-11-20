package com.houseofel.blueprint;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Watches plugins/HEL-Blueprint/tiles.json by modified time, so tiles the share-sync watcher adds are picked up
 * without /blueprint reload. Called from the async poll and from the main thread (startup, reload); synchronized.
 *
 * A file that doesn't parse (half written) keeps the previous catalog and is retried on every poll until it
 * does; the same error is only reported once.
 */
final class TilesWatcher {

    private final Path file;
    private final Consumer<String> warn;
    private long mtime = Long.MIN_VALUE;
    private String error;

    TilesWatcher(Path file, Consumer<String> warn) {
        this.file = file;
        this.warn = warn;
    }

    /** The new catalog when the file's modified time changed since the last good read and it parses, else null. */
    synchronized TileCatalog poll() {
        try {
            if (!Files.exists(file) || Files.getLastModifiedTime(file).toMillis() == mtime) {
                return null;
            }
        } catch (IOException e) {
            return null;
        }
        return read(false);
    }

    /** Reads now, changed or not (startup and /blueprint reload). Null when it can't be read. */
    synchronized TileCatalog load() {
        return read(true);
    }

    private TileCatalog read(boolean always) {
        try {
            long m = Files.getLastModifiedTime(file).toMillis();
            TileCatalog next = TileCatalog.parse(Files.readString(file, StandardCharsets.UTF_8));
            mtime = m;
            error = null;
            return next;
        } catch (IOException | IllegalArgumentException e) {
            if (always || !Objects.equals(e.getMessage(), error)) {
                warn.accept("tiles.json not readable (" + e.getMessage() + "); keeping the previous tiles");
            }
            error = e.getMessage();
            return null;
        }
    }

    /** Why the last read failed, or null. */
    synchronized String error() {
        return error;
    }
}
