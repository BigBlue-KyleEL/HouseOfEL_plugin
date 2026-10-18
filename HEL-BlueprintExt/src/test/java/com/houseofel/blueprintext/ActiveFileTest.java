package com.houseofel.blueprintext;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ActiveFileTest {

    @TempDir
    Path dir;

    /** Exactly what HEL-Blueprint's ActiveState.toJson writes. */
    static final String WRITTEN = """
            {
              "tile": "SnowyIsland_A2_T01",
              "pack": "SnowyIsland_A2_T01.blueprint.mcpack",
              "packUuid": "d5f0cdf6-a3e2-4a37-93db-09ba3a85586f",
              "carrierUuid": "11111111-2222-3333-4444-555555555555",
              "since": "2026-10-18T12:00:00Z"
            }
            """;

    @Test
    void readsThePluginsFormat() {
        ActiveFile.Snapshot s = ActiveFile.parse(WRITTEN);
        assertEquals("SnowyIsland_A2_T01", s.tile());
        assertEquals("SnowyIsland_A2_T01.blueprint.mcpack", s.pack());
        assertEquals(UUID.fromString("d5f0cdf6-a3e2-4a37-93db-09ba3a85586f"), s.packUuid());
        assertEquals(UUID.fromString("11111111-2222-3333-4444-555555555555"), s.carrierUuid());
        assertTrue(s.hasPack());
    }

    @Test
    void nullsMeanNoBlueprint() {
        ActiveFile.Snapshot s = ActiveFile.parse(
                "{\"tile\": null, \"pack\": null, \"packUuid\": null, \"carrierUuid\": null, \"since\": \"x\"}");
        assertFalse(s.hasPack());
        assertNull(s.carrierUuid());
    }

    @Test
    void pathsInPackNameAreRejected() {
        assertNull(ActiveFile.parse("{\"tile\": \"T\", \"pack\": \"../../server.properties\"}").pack());
        assertNull(ActiveFile.parse("{\"tile\": \"T\", \"pack\": \"sub/x.mcpack\"}").pack());
    }

    @Test
    void missingOrBrokenFileIsNone() throws Exception {
        Path file = dir.resolve("active.json");
        ActiveFile active = new ActiveFile(() -> file);
        assertEquals(ActiveFile.Snapshot.NONE, active.get());
        assertNotNull(active.problem());
        Files.writeString(file, "{not json");
        assertEquals(ActiveFile.Snapshot.NONE, active.get());
        assertEquals(ActiveFile.Snapshot.NONE, new ActiveFile(() -> null).get());
    }

    @Test
    void picksUpChangesToTheFile() throws Exception {
        Path file = dir.resolve("active.json");
        ActiveFile active = new ActiveFile(() -> file);
        Files.writeString(file, WRITTEN);
        assertEquals("SnowyIsland_A2_T01", active.get().tile());
        Files.writeString(file, "{\"tile\": null, \"pack\": null, \"packUuid\": null, \"carrierUuid\": null, \"since\": \"later\"}");
        Files.setLastModifiedTime(file, FileTime.fromMillis(Files.getLastModifiedTime(file).toMillis() + 2000));
        assertNull(active.get().tile());
    }
}
