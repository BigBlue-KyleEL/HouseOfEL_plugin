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
        Map<UUID, ViewsFile.PlayerViews> v = ViewsFile.parse(WRITTEN);
        assertEquals(new ViewsFile.View(5, 1, 2, true), v.get(A).base());
        assertEquals(new ViewsFile.View(0, 2, 6, false), v.get(B).base());
    }

    @Test
    void allModeAndMissingFieldsUseDefaults() {
        Map<UUID, ViewsFile.PlayerViews> v = ViewsFile.parse("{\"players\": {\"" + A + "\": {\"mode\": \"all\"}}}");
        assertEquals(ViewsFile.View.DEFAULT, v.get(A).base());
        assertEquals(new ViewsFile.View(0, 0, 4, true), ViewsFile.View.DEFAULT);
    }

    @Test
    void outOfRangeValuesAreClamped() {
        Map<UUID, ViewsFile.PlayerViews> v = ViewsFile.parse(
                "{\"players\": {\"" + A + "\": {\"layer\": 999, \"opacity\": -3, \"mode\": \"bogus\"}}}");
        assertEquals(new ViewsFile.View(ViewsFile.MAX_LAYER, 0, 0, true), v.get(A).base());
    }

    @Test
    void badEntriesAreSkipped() {
        Map<UUID, ViewsFile.PlayerViews> v = ViewsFile.parse(
                "{\"players\": {\"not-a-uuid\": {\"layer\": 1}, \"" + A + "\": 7, \"" + B + "\": {\"layer\": \"x\"}}}");
        assertEquals(Map.of(B, ViewsFile.PlayerViews.DEFAULT), v);
        assertTrue(ViewsFile.parse("{}").isEmpty());
    }

    /** Exactly what HEL-Blueprint's ViewStore writes with per-tile views (ViewStoreTest.TILE_CONTRACT). */
    static final String WRITTEN_TILES = """
            {
              "players": {
                "00000000-0000-0000-0009-01cdc0ffee01": {
                  "layer": 0,
                  "mode": "all",
                  "opacity": 4,
                  "visible": true,
                  "tiles": {
                    "SnowyIsland_A2_T01": {
                      "layer": 5,
                      "mode": "single",
                      "opacity": 4,
                      "visible": true
                    },
                    "SnowyIsland_A2_T02": {
                      "layer": 0,
                      "mode": "all",
                      "opacity": 4,
                      "visible": false
                    }
                  }
                }
              }
            }
            """;

    @Test
    void readsPerTileViews() {
        ViewsFile.PlayerViews pv = ViewsFile.parse(WRITTEN_TILES).get(A);
        assertEquals(new ViewsFile.View(5, 1, 4, true), pv.of("SnowyIsland_A2_T01"));
        assertEquals(new ViewsFile.View(0, 0, 4, false), pv.of("SnowyIsland_A2_T02"));
        assertEquals(ViewsFile.View.DEFAULT, pv.of("SnowyIsland_A2_T03"), "other tiles use the base view");
        assertEquals(ViewsFile.View.DEFAULT, pv.of(null));
    }

    @Test
    void flatOldViewAppliesToEveryTile() {
        Map<UUID, ViewsFile.PlayerViews> v = ViewsFile.parse(WRITTEN);
        assertEquals(new ViewsFile.View(5, 1, 2, true), v.get(A).of("SnowyIsland_A2_T01"));
        assertEquals(new ViewsFile.View(5, 1, 2, true), v.get(A).of("SnowyIsland_A2_T02"));
    }

    @Test
    void tileEntryMissingFieldsFallBackToTheBase() {
        ViewsFile.PlayerViews pv = ViewsFile.parse("{\"players\": {\"" + A
                + "\": {\"opacity\": 1, \"tiles\": {\"X\": {\"layer\": 3}, \"Bad\": 4}}}}").get(A);
        assertEquals(new ViewsFile.View(3, 0, 1, true), pv.of("X"));
        assertEquals(pv.base(), pv.of("Bad"));
    }

    @Test
    void cachesUntilTheFileChangesAndKeepsLastGoodOnBadWrite() throws Exception {
        Path file = dir.resolve("views.json");
        ViewsFile views = new ViewsFile(() -> file);
        assertTrue(views.get().isEmpty());
        assertEquals(ViewsFile.View.DEFAULT, views.of(A, "SnowyIsland_A2_T01"));

        Files.writeString(file, WRITTEN);
        assertEquals(5, views.of(A, "SnowyIsland_A2_T01").layer());

        Files.writeString(file, "{ not json");
        Files.setLastModifiedTime(file, FileTime.fromMillis(Files.getLastModifiedTime(file).toMillis() + 5000));
        assertEquals(5, views.of(A, "SnowyIsland_A2_T01").layer(), "a broken write keeps the last good views");
        assertNotNull(views.problem());

        Files.delete(file);
        assertTrue(views.get().isEmpty());
    }
}
