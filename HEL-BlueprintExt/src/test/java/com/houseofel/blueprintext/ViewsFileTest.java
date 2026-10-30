package com.houseofel.blueprintext;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ViewsFileTest {

    @TempDir
    Path dir;

    static final UUID A = UUID.fromString("00000000-0000-0000-0009-01cdc0ffee01");
    static final UUID B = UUID.fromString("00000000-0000-0000-0009-01cdc0ffee02");

    /** Exactly what HEL-Blueprint's ViewStore writes. */
    static final String WRITTEN = """
            {
              "players": {
                "00000000-0000-0000-0009-01cdc0ffee01": {
                  "layer": 5,
                  "mode": "single",
                  "opacity": 2,
                  "visible": true
                },
                "00000000-0000-0000-0009-01cdc0ffee02": {
                  "layer": 0,
                  "mode": "up_to",
                  "opacity": 6,
                  "visible": false
                }
              }
            }
            """;

    @Test
    void readsThePluginsFormat() {
        Map<UUID, ViewsFile.View> v = ViewsFile.parse(WRITTEN);
        assertEquals(new ViewsFile.View(5, 1, 2, true), v.get(A));
        assertEquals(new ViewsFile.View(0, 2, 6, false), v.get(B));
    }

    @Test
    void allModeAndMissingFieldsUseDefaults() {
        Map<UUID, ViewsFile.View> v = ViewsFile.parse("{\"players\": {\"" + A + "\": {\"mode\": \"all\"}}}");
        assertEquals(ViewsFile.View.DEFAULT, v.get(A));
        assertEquals(new ViewsFile.View(0, 0, 4, true), ViewsFile.View.DEFAULT);
    }

    @Test
    void outOfRangeValuesAreClamped() {
        Map<UUID, ViewsFile.View> v = ViewsFile.parse(
                "{\"players\": {\"" + A + "\": {\"layer\": 999, \"opacity\": -3, \"mode\": \"bogus\"}}}");
        assertEquals(new ViewsFile.View(ViewsFile.MAX_LAYER, 0, 0, true), v.get(A));
    }

    @Test
    void badEntriesAreSkipped() {
        Map<UUID, ViewsFile.View> v = ViewsFile.parse(
                "{\"players\": {\"not-a-uuid\": {\"layer\": 1}, \"" + A + "\": 7, \"" + B + "\": {\"layer\": \"x\"}}}");
        assertEquals(Map.of(B, ViewsFile.View.DEFAULT), v);
        assertTrue(ViewsFile.parse("{}").isEmpty());
    }

    @Test
    void changesListsOnlyDifferences() {
        ViewsFile.View five = new ViewsFile.View(5, 1, 4, true);
        assertEquals(Map.of(A, five), ViewsFile.changes(Map.of(A, five, B, ViewsFile.View.DEFAULT),
                Map.of(B, ViewsFile.View.DEFAULT)));
        assertTrue(ViewsFile.changes(Map.of(A, five), Map.of(A, five)).isEmpty());
    }

    @Test
    void playerRemovedFromFileGoesBackToDefault() {
        ViewsFile.View five = new ViewsFile.View(5, 1, 4, true);
        assertEquals(Map.of(A, ViewsFile.View.DEFAULT), ViewsFile.changes(Map.of(), Map.of(A, five)));
        assertTrue(ViewsFile.changes(Map.of(), Map.of(B, ViewsFile.View.DEFAULT)).isEmpty());
    }

    @Test
    void cachesUntilTheFileChangesAndKeepsLastGoodOnBadWrite() throws Exception {
        Path file = dir.resolve("views.json");
        ViewsFile views = new ViewsFile(() -> file);
        assertTrue(views.get().isEmpty());
        assertEquals(ViewsFile.View.DEFAULT, views.of(A));

        Files.writeString(file, WRITTEN);
        assertEquals(5, views.of(A).layer());

        Files.writeString(file, "{ not json");
        Files.setLastModifiedTime(file, FileTime.fromMillis(Files.getLastModifiedTime(file).toMillis() + 5000));
        assertEquals(5, views.of(A).layer(), "a broken write keeps the last good views");
        assertNotNull(views.problem());

        Files.delete(file);
        assertTrue(views.get().isEmpty());
    }
}
