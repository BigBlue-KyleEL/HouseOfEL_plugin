package com.houseofel.blueprintext;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Per-slot copies of the blueprint packs ({@link PackRewriter}), cached on disk under the extension's data folder
 * (Geyser only loads packs from a path). A copy is named after its source pack, slot and a hash of
 * (file name, mtime, size, slot, rewrite version), so a changed pack or a new slot builds a fresh copy and older
 * copies of the same pack in the same slot are deleted.
 */
final class SlotPacks {

    static final int DEFAULT_POOL = 32;

    /** config.properties slot-pool-size: 1..256, default 32. */
    static int poolSize(String value) {
        if (value == null || value.isBlank()) {
            return DEFAULT_POOL;
        }
        try {
            return Math.max(1, Math.min(256, Integer.parseInt(value.trim())));
        } catch (NumberFormatException e) {
            return DEFAULT_POOL;
        }
    }

    private final Path dir;
    private final Consumer<String> log;

    SlotPacks(Path dir, Consumer<String> log) {
        this.dir = dir;
        this.log = log;
    }

    /** The slot copy of this pack file, building it if needed. Throws when the source can't be read or rewritten. */
    synchronized Path get(Path source, int slot) throws IOException {
        long mtime = Files.getLastModifiedTime(source).toMillis();
        long size = Files.size(source);
        String base = baseName(source);
        Path target = dir.resolve(base + ".s" + slot + "." + key(source.getFileName().toString(), mtime, size, slot) + ".mcpack");
        if (Files.isRegularFile(target)) {
            return target;
        }
        Files.createDirectories(dir);
        long start = System.nanoTime();
        Map<String, byte[]> files;
        try (InputStream in = Files.newInputStream(source)) {
            files = PackRewriter.readZip(in);
        }
        PackRewriter.Result r = PackRewriter.rewrite(files, slot);
        Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
        try (OutputStream out = Files.newOutputStream(tmp)) {
            PackRewriter.writeZip(r.files(), out);
        }
        try {
            Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        }
        deleteOlder(base, slot, target);
        log.accept("Built slot " + slot + " copy of " + source.getFileName() + " (" + r.renames().size() + " ids/textures renamed, "
                + Files.size(target) / 1024 + " KiB, " + (System.nanoTime() - start) / 1_000_000 + " ms)"
                + (r.keptIds().isEmpty() ? "" : "; kept as-is: " + String.join(", ", r.keptIds())));
        return target;
    }

    private void deleteOlder(String base, int slot, Path keep) {
        try (DirectoryStream<Path> old = Files.newDirectoryStream(dir, base + ".s" + slot + ".*.mcpack")) {
            for (Path p : old) {
                if (!p.equals(keep)) {
                    Files.deleteIfExists(p);
                }
            }
        } catch (IOException e) {
            log.accept("Could not tidy old slot copies of " + base + ": " + e.getMessage());
        }
    }

    static String baseName(Path source) {
        String n = source.getFileName().toString();
        return n.endsWith(".mcpack") ? n.substring(0, n.length() - ".mcpack".length()) : n;
    }

    static String key(String fileName, long mtime, long size, int slot) {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            byte[] h = sha.digest((fileName + "|" + mtime + "|" + size + "|" + slot + "|v" + PackRewriter.VERSION)
                    .getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(h, 0, 6);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
