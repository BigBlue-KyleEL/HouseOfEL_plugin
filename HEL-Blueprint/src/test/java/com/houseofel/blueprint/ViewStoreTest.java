package com.houseofel.blueprint;

import com.houseofel.blueprint.BlueprintView.Mode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ViewStoreTest {

    @TempDir
    Path dir;

    static final UUID A = UUID.fromString("00000000-0000-0000-0009-01cdc0ffee01");
    static final UUID B = UUID.fromString("00000000-0000-0000-0009-01cdc0ffee02");

    /** Must stay identical to HEL-BlueprintExt's ViewsFileTest.WRITTEN: that is the reader's side of the contract. */
    static final String CONTRACT = """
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
    void writesExactlyTheContractFormat() {
        ViewStore s = new ViewStore();
        s.put(B, new BlueprintView(0, Mode.UP_TO, 6, false));
        s.put(A, new BlueprintView(5, Mode.SINGLE, 2, true));
        assertEquals(CONTRACT, s.toJson());
    }

    @Test
    void roundTrips() {
        ViewStore s = ViewStore.fromJson(CONTRACT);
        assertEquals(new BlueprintView(5, Mode.SINGLE, 2, true), s.get(A));
        assertEquals(new BlueprintView(0, Mode.UP_TO, 6, false), s.get(B));
        assertEquals(CONTRACT, s.toJson());
    }

    @Test
    void defaultViewsAreNotStored() {
        ViewStore s = new ViewStore();
        s.put(A, BlueprintView.DEFAULT.setLayer(3, 71));
        s.put(A, BlueprintView.DEFAULT);
        assertEquals(0, s.size());
        assertEquals(BlueprintView.DEFAULT, s.get(A));
        assertEquals("{\n  \"players\": {}\n}\n", s.toJson());
    }

    @Test
    void badEntriesAreSkippedOthersKept() {
        ViewStore s = ViewStore.fromJson("{\"players\": {\"nope\": {\"layer\": 1}, \"" + A + "\": {\"layer\": 9, \"opacity\": 99}}}");
        assertEquals(new BlueprintView(9, Mode.ALL, 6, true), s.get(A));
        assertEquals(1, s.size());
    }

    /** Must stay identical to HEL-BlueprintExt's ViewsFileTest.WRITTEN_TILES. */
    static final String TILE_CONTRACT = """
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
    void perTileViewsAreSeparateAndFallBackToTheBase() {
        ViewStore s = new ViewStore();
        s.put(A, "SnowyIsland_A2_T02", BlueprintView.DEFAULT.toggle());
        s.put(A, "SnowyIsland_A2_T01", BlueprintView.DEFAULT.setLayer(5, 71));
        assertEquals(TILE_CONTRACT, s.toJson());
        assertEquals(BlueprintView.DEFAULT.setLayer(5, 71), s.get(A, "SnowyIsland_A2_T01"));
        assertFalse(s.get(A, "SnowyIsland_A2_T02").visible());
        assertEquals(BlueprintView.DEFAULT, s.get(A, "SnowyIsland_A2_T03"), "untouched tile = base view");
        assertEquals(BlueprintView.DEFAULT, s.get(A));

        ViewStore back = ViewStore.fromJson(TILE_CONTRACT);
        assertEquals(TILE_CONTRACT, back.toJson());
        assertEquals(s.get(A, "SnowyIsland_A2_T01"), back.get(A, "SnowyIsland_A2_T01"));

        // Setting a tile back to the base view drops its entry; nothing left = player not written.
        s.put(A, "SnowyIsland_A2_T01", BlueprintView.DEFAULT);
        s.put(A, "SnowyIsland_A2_T02", BlueprintView.DEFAULT);
        assertEquals(0, s.size());
    }

    @Test
    void oldFlatViewBecomesTheBaseForEveryTile() {
        ViewStore s = ViewStore.fromJson(CONTRACT);
        assertEquals(new BlueprintView(5, Mode.SINGLE, 2, true), s.get(A, "SnowyIsland_A2_T01"));
        assertEquals(new BlueprintView(5, Mode.SINGLE, 2, true), s.get(A, "SnowyIsland_A2_T02"));
        s.put(A, "SnowyIsland_A2_T02", s.get(A, "SnowyIsland_A2_T02").toggle());
        assertTrue(s.get(A, "SnowyIsland_A2_T01").visible(), "changing one tile leaves the others");
    }

    @Test
    void writeIsAtomicAndReadable() throws Exception {
        Path file = dir.resolve("sub").resolve("views.json");
        assertEquals(0, ViewStore.read(file).size(), "missing file = nobody has a view yet");
        ViewStore s = ViewStore.fromJson(CONTRACT);
        s.write(file);
        assertEquals(CONTRACT, Files.readString(file));
        assertFalse(Files.exists(file.resolveSibling("views.json.tmp")));
        assertEquals(s.get(A), ViewStore.read(file).get(A));
    }
}
