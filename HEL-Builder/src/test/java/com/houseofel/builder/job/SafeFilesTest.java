package com.houseofel.builder.job;

import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

/** A hard shutdown while saving must cost at most the last few moments, never the whole save or the other saves. */
class SafeFilesTest {
    @TempDir
    Path dir;

    private final List<String> warnings = new ArrayList<>();
    private final Logger log = capture();

    private Logger capture() {
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        logger.addHandler(new Handler() {
            @Override public void publish(LogRecord r) { if (r.getLevel() == Level.WARNING) warnings.add(r.getMessage()); }
            @Override public void flush() { }
            @Override public void close() { }
        });
        return logger;
    }

    private static String text(String s) {
        if (s.isBlank()) throw new IllegalArgumentException("blank");
        return s;
    }

    private void nullOut(Path file, int size) throws IOException {
        Files.write(file, new byte[size]);
    }

    @Test
    void writeKeepsThePreviousSaveAsBackupAndLeavesNoTempFile() throws IOException {
        Path f = dir.resolve("sub/a.yml");
        SafeFiles.write(f, "one");
        SafeFiles.write(f, "two");
        SafeFiles.write(f, "three");
        assertEquals("three", Files.readString(f));
        assertEquals("two", Files.readString(dir.resolve("sub/a.yml.bak")), "exactly one backup: the save before this one");
        assertFalse(Files.exists(dir.resolve("sub/a.yml.tmp")));
    }

    @Test
    void aGoodFileLoadsWithoutAWarning() throws IOException {
        Path f = dir.resolve("a.yml");
        SafeFiles.write(f, "good");
        assertEquals("good", SafeFiles.load(f, SafeFilesTest::text, log, "Test save"));
        assertTrue(warnings.isEmpty());
    }

    @Test
    void aNullByteFileFallsBackToItsBackupWarnsAndQuarantines() throws IOException {
        Path f = dir.resolve("a.yml");
        SafeFiles.write(f, "older");
        SafeFiles.write(f, "newer");
        nullOut(f, 1673);   // what the 2026-11-05 power cut left behind
        assertEquals("older", SafeFiles.load(f, SafeFilesTest::text, log, "Test save"));
        assertEquals("older", Files.readString(f), "restored in place");
        assertEquals(1673, Files.size(dir.resolve("quarantine/a.yml")), "the broken file is kept, not deleted");
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).contains("Restored it from its backup"), warnings.get(0));
    }

    @Test
    void aBrokenFileWithNoBackupIsQuarantinedAndTheNextOneStillLoads() throws IOException {
        Path broken = dir.resolve("a.yml");
        Path good = dir.resolve("b.yml");
        nullOut(broken, 100);
        SafeFiles.write(good, "fine");
        List<String> loaded = new ArrayList<>();
        for (Path p : SafeFiles.saves(dir, ".yml")) {
            String value = SafeFiles.load(p, SafeFilesTest::text, log, "Test save");
            if (value != null) loaded.add(value);
        }
        assertEquals(List.of("fine"), loaded);
        assertFalse(Files.exists(broken));
        assertTrue(Files.exists(dir.resolve("quarantine/a.yml")));
        assertTrue(warnings.get(0).contains("no usable backup"), warnings.get(0));
    }

    @Test
    void aDamagedSaveNeverReplacesAGoodBackup() throws IOException {
        Path f = dir.resolve("a.yml");
        SafeFiles.write(f, "good");
        SafeFiles.write(f, "good2");
        nullOut(f, 50);
        SafeFiles.write(f, "after");
        assertEquals("good", Files.readString(dir.resolve("a.yml.bak")));
    }

    @Test
    void aCrashMidSwapLeavesOnlyTheBackupAndItStillLoads() throws IOException {
        Path f = dir.resolve("a.yml");
        Files.writeString(dir.resolve("a.yml.bak"), "kept");
        Files.write(dir.resolve("a.yml.tmp"), new byte[10]);
        assertEquals(List.of(f), SafeFiles.saves(dir, ".yml"));
        assertEquals("kept", SafeFiles.load(f, SafeFilesTest::text, log, "Test save"));
        assertEquals("kept", Files.readString(f));
    }

    @Test
    void anUnparseableBackupIsAlsoQuarantined() throws IOException {
        Path f = dir.resolve("a.yml");
        nullOut(f, 10);
        Files.writeString(dir.resolve("a.yml.bak"), "   ");
        assertNull(SafeFiles.load(f, SafeFilesTest::text, log, "Test save"));
        assertTrue(Files.exists(dir.resolve("quarantine/a.yml")));
        assertTrue(Files.exists(dir.resolve("quarantine/a.yml.bak")));
    }

    @Test
    void quarantineNeverOverwritesAnEarlierBrokenFile() throws IOException {
        Path f = dir.resolve("a.yml");
        nullOut(f, 10);
        SafeFiles.load(f, SafeFilesTest::text, log, "Test save");
        nullOut(f, 20);
        SafeFiles.load(f, SafeFilesTest::text, log, "Test save");
        assertEquals(10, Files.size(dir.resolve("quarantine/a.yml")));
        assertEquals(20, Files.size(dir.resolve("quarantine/a.yml.1")));
    }

    @Test
    void deleteRemovesTheBackupToo() throws IOException {
        Path f = dir.resolve("a.yml");
        SafeFiles.write(f, "one");
        SafeFiles.write(f, "two");
        SafeFiles.delete(f);
        assertEquals(List.of(), SafeFiles.saves(dir, ".yml"));
    }

    @Test
    void savesIgnoresTheQuarantineFolderAndATemp() throws IOException {
        Files.createDirectories(dir.resolve("quarantine"));
        Files.writeString(dir.resolve("quarantine/old.yml"), "x");
        Files.writeString(dir.resolve("a.yml.tmp"), "x");
        assertEquals(List.of(), SafeFiles.saves(dir, ".yml"));
    }

    // ------------------------------------------------------------------ the real stores

    private JobState cofferdam(String id) {
        JobState s = new JobState();
        s.jobType = JobType.COFFERDAM;
        s.npcId = 12;
        s.playerId = UUID.randomUUID();
        s.worldName = "world";
        s.minX = 1; s.maxX = 9; s.minZ = 2; s.maxZ = 8; s.minY = 55; s.maxY = 62;
        s.cofferdamId = id;
        return s;
    }

    private Plugin plugin() {
        File data = dir.toFile();
        return (Plugin) Proxy.newProxyInstance(Plugin.class.getClassLoader(), new Class<?>[]{Plugin.class}, (p, m, a) -> switch (m.getName()) {
            case "getDataFolder" -> data;
            case "getLogger" -> log;
            default -> throw new UnsupportedOperationException(m.getName());
        });
    }

    @Test
    void aCofferdamWatchRoundTripsAndSurvivesNullBytes() throws Exception {
        CofferdamWatchService.Watch watch = new CofferdamWatchService.Watch(cofferdam("dam-1"), 5000L);
        watch.cursor = 42;
        watch.pendingCredit = 3;
        watch.shortage = true;
        Path f = dir.resolve("cofferdam-watches/dam-1.yml");
        SafeFiles.write(f, watch.encode());
        watch.cursor = 99;
        SafeFiles.write(f, watch.encode());
        nullOut(f, 2000);
        CofferdamWatchService.Watch loaded = SafeFiles.load(f, CofferdamWatchService.Watch::decode, log, "Cofferdam watch");
        assertEquals("dam-1", loaded.state.cofferdamId);
        assertEquals(5000L, loaded.expires);
        assertEquals(42, loaded.cursor, "the backup is the save before the damaged one");
        assertEquals(3, loaded.pendingCredit);
        assertTrue(loaded.shortage);
    }

    @Test
    void theCursorAloneIsNotWorthASave() {
        CofferdamWatchService.Watch watch = new CofferdamWatchService.Watch(cofferdam("dam-1"), 5000L);
        String before = watch.importantPart();
        watch.cursor = 500;
        assertEquals(before, watch.importantPart());
        watch.pendingCredit = 1;
        assertNotEquals(before, watch.importantPart());
    }

    @Test
    void aWatchFileMissingItsJobIsTreatedAsDamaged() throws IOException {
        Path f = dir.resolve("a.yml");
        Files.writeString(f, "expires: 5\n", StandardCharsets.UTF_8);
        assertNull(SafeFiles.load(f, CofferdamWatchService.Watch::decode, log, "Cofferdam watch"));
        assertTrue(Files.exists(dir.resolve("quarantine/a.yml")));
    }

    @Test
    void jobSavesLoadBackAndFallBackToTheBackup() throws IOException {
        JobStateStore store = new JobStateStore(plugin());
        JobState state = cofferdam("dam-2");
        state.buildCursor = 7;
        store.save(state);
        state.buildCursor = 8;
        store.save(state);
        assertEquals(8, store.loadAll().get(0).buildCursor);
        nullOut(dir.resolve("jobs/12.yml"), 500);
        List<JobState> loaded = store.loadAll();
        assertEquals(1, loaded.size());
        assertEquals(7, loaded.get(0).buildCursor);
        store.delete(12);
        assertTrue(store.loadAll().isEmpty());
    }

    @Test
    void offlineMessagesSurviveADamagedFile() throws IOException {
        PendingNotificationStore store = new PendingNotificationStore(plugin());
        UUID id = UUID.randomUUID();
        store.add(id, "first");
        store.add(id, "second");
        nullOut(dir.resolve("pending_notifications.yml"), 300);
        assertEquals(List.of("first"), store.takeAll(id), "the backup is one message behind, not empty");
    }
}
