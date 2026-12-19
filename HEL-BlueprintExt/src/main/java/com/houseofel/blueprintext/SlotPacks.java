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
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Per-slot copies of the blueprint packs ({@link PackRewriter}), cached on disk under the extension's data folder
 * (Geyser only loads packs from a path). A copy is named after its source pack, slot and a hash of
 * (file name, mtime, size, slot, rewrite version), so a changed pack or a new slot builds a fresh copy and older
 * copies of the same pack in the same slot are deleted. The slim variant ({@link SlimPack}) of a copy is cached the
 * same way, as its own file made from the full copy.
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
    /** Slim copies that can't be made from their pack as it is now, so it isn't re-read and re-logged every few seconds. */
    private final Set<Path> notSlimmable = new HashSet<>();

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
        PackRewriter.Result r = PackRewriter.rewrite(read(source), slot);
        write(r.files(), target);
        deleteOlder(base + ".s" + slot, target);
        log.accept("Built slot " + slot + " copy of " + source.getFileName() + " (" + r.renames().size() + " ids/textures renamed, "
                + Files.size(target) / 1024 + " KiB, " + (System.nanoTime() - start) / 1_000_000 + " ms)"
                + (r.keptIds().isEmpty() ? "" : "; kept as-is: " + String.join(", ", r.keptIds())));
        return target;
    }

    /**
     * The slim variant of this pack's slot copy, building it (and the copy) if needed. Null (logged once, until the pack
     * changes) when the pack isn't wired in a way {@link SlimPack} knows.
     */
    synchronized Path getSlim(Path source, int slot) throws IOException {
        long mtime = Files.getLastModifiedTime(source).toMillis();
        long size = Files.size(source);
        String base = baseName(source) + ".slim" + slot;   // not ".s<slot>.": the full copies' tidy-up must not match it
        Path target = dir.resolve(base + "." + key("slim" + SlimPack.VERSION + "|" + source.getFileName(), mtime, size, slot) + ".mcpack");
        if (Files.isRegularFile(target)) {
            return target;
        }
        if (notSlimmable.contains(target)) {
            return null;
        }
        Path full = get(source, slot);
        long start = System.nanoTime();
        Map<String, byte[]> slim;
        try {
            slim = SlimPack.slim(read(full));
        } catch (IllegalArgumentException e) {
            notSlimmable.add(target);
            log.accept("No slim copy of " + source.getFileName() + ", slim devices get the full one: " + e.getMessage());
            return null;
        }
        write(slim, target);
        deleteOlder(base, target);
        log.accept("Built slim slot " + slot + " copy of " + source.getFileName() + " (" + Files.size(full) / 1024 + " -> "
                + Files.size(target) / 1024 + " KiB, " + (System.nanoTime() - start) / 1_000_000 + " ms)");
        return target;
    }

    private static Map<String, byte[]> read(Path pack) throws IOException {
        try (InputStream in = Files.newInputStream(pack)) {
            return PackRewriter.readZip(in);
        }
    }

    private static void write(Map<String, byte[]> files, Path target) throws IOException {
        Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
        try (OutputStream out = Files.newOutputStream(tmp)) {
            PackRewriter.writeZip(files, out);
        }
        try {
            Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private void deleteOlder(String prefix, Path keep) {
        try (DirectoryStream<Path> old = Files.newDirectoryStream(dir, prefix + ".*.mcpack")) {
            for (Path p : old) {
                if (!p.equals(keep)) {
                    Files.deleteIfExists(p);
                }
            }
        } catch (IOException e) {
            log.accept("Could not tidy old copies " + prefix + ": " + e.getMessage());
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
