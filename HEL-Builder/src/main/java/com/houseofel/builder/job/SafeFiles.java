package com.houseofel.builder.job;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * Save files that survive a hard shutdown. Writing a file only hands it to Windows, which puts it on disk a little
 * later; if the power goes first, the file keeps its size but holds nothing but null bytes (this is what ate 11
 * Cofferdam watches on 2026-11-05). So a save is: write a temp file, force it onto the disk, keep the last good save as
 * {@code <name>.bak}, then swap the temp file in. A load that finds a damaged file falls back to the {@code .bak} and
 * moves what it can't read to a {@code quarantine} folder, so nothing is deleted and one bad file never stops the rest.
 */
final class SafeFiles {
    static final String BACKUP = ".bak";
    static final String TEMP = ".tmp";
    static final String QUARANTINE = "quarantine";

    @FunctionalInterface
    interface Parser<T> {
        T parse(String text) throws Exception;
    }

    private SafeFiles() {
    }

    static void write(Path target, String content) throws IOException {
        Files.createDirectories(target.getParent());
        Path temp = sibling(target, TEMP);
        try (FileChannel channel = FileChannel.open(temp, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING,
                StandardOpenOption.WRITE)) {
            ByteBuffer buffer = ByteBuffer.wrap(content.getBytes(StandardCharsets.UTF_8));
            while (buffer.hasRemaining()) channel.write(buffer);
            channel.force(true);
        }
        // Only a readable save becomes the backup: a damaged one must never replace a good backup.
        if (Files.exists(target) && damage(Files.readAllBytes(target)) == null) move(target, sibling(target, BACKUP));
        move(temp, target);
    }

    /**
     * Reads one save, falling back to its backup.
     *
     * @return the parsed save, or null when neither the file nor its backup can be read
     */
    static <T> T load(Path target, Parser<T> parser, Logger log, String what) {
        Path backup = sibling(target, BACKUP);
        String problem;
        try {
            if (Files.exists(target)) return parse(target, parser);
            problem = "the file is missing";
        } catch (Exception e) {
            problem = e.getMessage();
        }
        String name = target.getFileName().toString();
        if (Files.exists(backup)) {
            try {
                T value = parse(backup, parser);
                String text = Files.readString(backup, StandardCharsets.UTF_8);
                if (Files.exists(target)) quarantine(target, log);
                write(target, text);
                log.warning(what + " " + name + " could not be read (" + problem + "). Restored it from its backup, "
                        + "so the last few moments of progress may be missing.");
                return value;
            } catch (Exception e) {
                log.warning(what + " " + name + ": its backup can't be read either (" + e.getMessage() + ").");
                quarantine(backup, log);
            }
        }
        if (Files.exists(target)) quarantine(target, log);
        log.warning(what + " " + name + " could not be read (" + problem + ") and has no usable backup, so it is lost. "
                + "The damaged file was moved to the " + QUARANTINE + " folder.");
        return null;
    }

    /** Every save in a folder, including one that only has its backup left (a crash in the middle of a swap). */
    static List<Path> saves(Path folder, String extension) {
        TreeSet<Path> found = new TreeSet<>();
        if (!Files.isDirectory(folder)) return List.of();
        try (Stream<Path> files = Files.list(folder)) {
            files.filter(Files::isRegularFile).forEach(p -> {
                String name = p.getFileName().toString();
                if (name.endsWith(extension)) found.add(p);
                else if (name.endsWith(extension + BACKUP)) {
                    found.add(p.resolveSibling(name.substring(0, name.length() - BACKUP.length())));
                }
            });
        } catch (IOException e) {
            throw new IllegalStateException("Cannot list " + folder, e);
        }
        return new ArrayList<>(found);
    }

    /** Removes a save for good, with its backup. */
    static void delete(Path target) throws IOException {
        Files.deleteIfExists(target);
        Files.deleteIfExists(sibling(target, BACKUP));
        Files.deleteIfExists(sibling(target, TEMP));
    }

    /** Null when the bytes look like a real save, otherwise what is wrong with them. */
    static String damage(byte[] bytes) {
        if (bytes.length == 0) return "the file is empty";
        for (byte b : bytes) {
            if (b == 0) return "the file holds null bytes, likely from a hard shutdown while saving";
        }
        return null;
    }

    private static <T> T parse(Path file, Parser<T> parser) throws Exception {
        byte[] bytes = Files.readAllBytes(file);
        String damage = damage(bytes);
        if (damage != null) throw new IOException(damage);
        return parser.parse(new String(bytes, StandardCharsets.UTF_8));
    }

    private static void quarantine(Path file, Logger log) {
        try {
            Path folder = file.resolveSibling(QUARANTINE);
            Files.createDirectories(folder);
            Path to = folder.resolve(file.getFileName());
            for (int i = 1; Files.exists(to); i++) to = folder.resolve(file.getFileName() + "." + i);
            Files.move(file, to);
        } catch (IOException e) {
            log.warning("Could not move " + file.getFileName() + " to the " + QUARANTINE + " folder: " + e.getMessage());
        }
    }

    private static Path sibling(Path target, String suffix) {
        return target.resolveSibling(target.getFileName() + suffix);
    }

    private static void move(Path from, Path to) throws IOException {
        try {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
