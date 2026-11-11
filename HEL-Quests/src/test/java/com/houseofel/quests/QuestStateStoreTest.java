package com.houseofel.quests;

import com.houseofel.quests.state.QuestProgress;
import com.houseofel.quests.state.QuestProgress.Status;
import com.houseofel.quests.state.QuestStateStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class QuestStateStoreTest {

    private static final UUID JAVA = UUID.fromString("6106fe7c-1172-442e-93ce-07ef01efa81a");
    /** Floodgate gives Bedrock players UUIDs of this shape (all-zero high bits + XUID). */
    private static final UUID BEDROCK = UUID.fromString("00000000-0000-0000-0009-01f2a3b4c5d6");

    @Test
    void unknownPlayerIsNotStarted(@TempDir Path dir) throws IOException {
        assertEquals(QuestProgress.NOT_STARTED, new QuestStateStore(dir).get(JAVA, "first_errand"));
    }

    @Test
    void stateSurvivesRestart(@TempDir Path dir) throws IOException {
        QuestStateStore a = new QuestStateStore(dir);
        a.set(JAVA, "first_errand", QuestProgress.active(2));
        a.set(BEDROCK, "first_errand", QuestProgress.claimed());
        a.set(BEDROCK, "other", QuestProgress.completed());

        // A fresh store = a server restart (nothing cached).
        QuestStateStore b = new QuestStateStore(dir);
        assertEquals(QuestProgress.active(2), b.get(JAVA, "first_errand"));
        assertEquals(Status.REWARD_CLAIMED, b.get(BEDROCK, "first_errand").status());
        assertEquals(Status.COMPLETED, b.get(BEDROCK, "other").status());
        assertTrue(Files.exists(dir.resolve(BEDROCK + ".yml")));
    }

    @Test
    void stateSurvivesRelogEviction(@TempDir Path dir) throws IOException {
        QuestStateStore s = new QuestStateStore(dir);
        s.set(BEDROCK, "q", QuestProgress.active(0));
        s.evict(BEDROCK);
        assertEquals(QuestProgress.active(0), s.get(BEDROCK, "q"));
    }

    @Test
    void resetReturnsToNotStartedOnDisk(@TempDir Path dir) throws IOException {
        QuestStateStore s = new QuestStateStore(dir);
        s.set(JAVA, "q", QuestProgress.claimed());
        s.set(JAVA, "keep", QuestProgress.active(1));
        s.reset(JAVA, "q");
        QuestStateStore fresh = new QuestStateStore(dir);
        assertEquals(QuestProgress.NOT_STARTED, fresh.get(JAVA, "q"));
        assertEquals(QuestProgress.active(1), fresh.get(JAVA, "keep"));
    }

    @Test
    void damagedFileIsRefusedAndNotOverwritten(@TempDir Path dir) throws IOException {
        Path file = dir.resolve(JAVA + ".yml");
        Files.writeString(file, "quests:\n  q:\n    status: REWARD_CLAIMED\n  : : broken [\n");
        String before = Files.readString(file);
        QuestStateStore s = new QuestStateStore(dir);
        assertThrows(IOException.class, () -> s.get(JAVA, "q"));
        assertThrows(IOException.class, () -> s.set(JAVA, "q", QuestProgress.active(0)));
        assertEquals(before, Files.readString(file));
    }

    @Test
    void unknownStatusIsRefused(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve(JAVA + ".yml"), "quests:\n  q:\n    status: HALF_DONE\n");
        IOException e = assertThrows(IOException.class, () -> new QuestStateStore(dir).get(JAVA, "q"));
        assertTrue(e.getMessage().contains("HALF_DONE"));
    }
}
