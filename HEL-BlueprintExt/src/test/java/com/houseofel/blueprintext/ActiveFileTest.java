package com.houseofel.blueprintext;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ActiveFileTest {

    @TempDir
    Path dir;

    static final UUID CARRIER_1 = UUID.fromString("11111111-2222-3333-4444-555555555555");
    static final UUID CARRIER_2 = UUID.fromString("66666666-7777-8888-9999-000000000000");

    /** Exactly what HEL-Blueprint's ActiveState.toJson writes for two tiles. */
    static final String WRITTEN = """
            {
              "tiles": [
                {
                  "tile": "SnowyIsland_A2_T01",
                  "pack": "SnowyIsland_A2_T01.blueprint.mcpack",
                  "packUuid": "d5f0cdf6-a3e2-4a37-93db-09ba3a85586f",
                  "carrierUuid": "11111111-2222-3333-4444-555555555555",
                  "since": "2026-10-18T12:00:00Z"
                },
                {
                  "tile": "SnowyIsland_A2_T02",
                  "pack": "SnowyIsland_A2_T02.blueprint.mcpack",
                  "packUuid": "94383191-31e0-4252-888b-7e063a5935a3",
                  "carrierUuid": "66666666-7777-8888-9999-000000000000",
                  "since": "2026-10-18T12:00:00Z"
                }
              ],
              "updated": "2026-10-18T12:00:00Z"
            }
            """;

    /** What the pre-multi-tile plugin wrote. */
    static final String OLD = """
            {
              "tile": "SnowyIsland_A2_T01",
              "pack": "SnowyIsland_A2_T01.blueprint.mcpack",
              "packUuid": "d5f0cdf6-a3e2-4a37-93db-09ba3a85586f",
              "carrierUuid": "11111111-2222-3333-4444-555555555555",
              "since": "2026-10-18T12:00:00Z"
            }
            """;

    @Test
    void readsThePluginsListFormat() {
        ActiveFile.Snapshot s = ActiveFile.parse(WRITTEN);
        assertEquals(2, s.tiles().size());
        ActiveFile.Tile t1 = s.tiles().get(0);
        assertEquals("SnowyIsland_A2_T01", t1.tile());
        assertEquals("SnowyIsland_A2_T01.blueprint.mcpack", t1.pack());
        assertEquals(UUID.fromString("d5f0cdf6-a3e2-4a37-93db-09ba3a85586f"), t1.packUuid());
        assertEquals(CARRIER_1, t1.carrierUuid());
        assertEquals(2, s.withPacks().size(), "both packs go to a joining player");
    }

    @Test
    void eachCarrierMapsToItsOwnTile() {
        ActiveFile.Snapshot s = ActiveFile.parse(WRITTEN);
        assertEquals("SnowyIsland_A2_T01", s.byCarrier(CARRIER_1).tile());
        assertEquals("SnowyIsland_A2_T02", s.byCarrier(CARRIER_2).tile());
        assertNull(s.byCarrier(UUID.randomUUID()));
        assertNull(s.byCarrier(null));
    }

    @Test
    void oldSingleTileFormatStillReads() {
        ActiveFile.Snapshot s = ActiveFile.parse(OLD);
        assertEquals(1, s.tiles().size());
        assertEquals("SnowyIsland_A2_T01", s.byCarrier(CARRIER_1).tile());
        assertEquals(1, s.withPacks().size());
    }

    @Test
    void nullsAndEmptyListMeanNoBlueprint() {
        assertEquals(ActiveFile.Snapshot.NONE, ActiveFile.parse(
                "{\"tile\": null, \"pack\": null, \"packUuid\": null, \"carrierUuid\": null, \"since\": \"x\"}"));
        assertEquals(ActiveFile.Snapshot.NONE, ActiveFile.parse("{\"tiles\": [], \"updated\": \"x\"}"));
    }

    @Test
    void tileWithoutPackOrCarrierIsListedButSendsNothing() {
        ActiveFile.Snapshot s = ActiveFile.parse("{\"tiles\": [{\"tile\": \"T\", \"pack\": null, \"carrierUuid\": null}]}");
        assertEquals(1, s.tiles().size());
        assertTrue(s.withPacks().isEmpty());
    }

    @Test
    void samePackFileIsOnlySentOnce() {
        ActiveFile.Snapshot s = ActiveFile.parse(
                "{\"tiles\": [{\"tile\": \"A\", \"pack\": \"x.mcpack\"}, {\"tile\": \"B\", \"pack\": \"x.mcpack\"}]}");
        assertEquals(List.of("A"), s.withPacks().stream().map(ActiveFile.Tile::tile).toList());
    }

    @Test
    void pathsInPackNameAreRejected() {
        assertNull(ActiveFile.parse("{\"tile\": \"T\", \"pack\": \"../../server.properties\"}").tiles().getFirst().pack());
        assertNull(ActiveFile.parse("{\"tiles\": [{\"tile\": \"T\", \"pack\": \"sub/x.mcpack\"}]}").tiles().getFirst().pack());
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
        assertEquals(2, active.get().tiles().size());
        // One tile unshared.
        Files.writeString(file, WRITTEN.replaceAll("(?s),\\s*\\{\\s*\"tile\": \"SnowyIsland_A2_T02\".*?}", ""));
        Files.setLastModifiedTime(file, FileTime.fromMillis(Files.getLastModifiedTime(file).toMillis() + 2000));
        assertEquals(List.of("SnowyIsland_A2_T01"), active.get().tiles().stream().map(ActiveFile.Tile::tile).toList());
    }

    // ------------------------------------------------------------------ slots

    @Test
    void readsSlotsAndSendsOneCopyPerSlot() {
        ActiveFile.Snapshot s = ActiveFile.parse("""
                {"tiles": [
                  {"tile": "A", "pack": "Same.mcpack", "carrierUuid": "11111111-2222-3333-4444-555555555555", "slot": 0},
                  {"tile": "B", "pack": "Same.mcpack", "carrierUuid": "66666666-7777-8888-9999-000000000000", "slot": 2},
                  {"tile": "C", "pack": "C.mcpack", "slot": "x"},
                  {"tile": "D", "pack": "D.mcpack", "slot": 1.5}]}
                """);
        assertEquals(0, s.byCarrier(CARRIER_1).slot());
        assertEquals(2, s.byCarrier(CARRIER_2).slot());
        assertNull(s.tiles().get(2).slot(), "not a number: no slot");
        assertNull(s.tiles().get(3).slot());
        // Same pack file in two slots = two copies; unslotted ones are sent as they are.
        assertEquals(List.of("A", "B", "C", "D"), s.withPacks().stream().map(ActiveFile.Tile::tile).toList());
    }

    @Test
    void loadKeyChangesWithSlotAndPackVersion() {
        ActiveFile.Tile t = new ActiveFile.Tile("A", "A.mcpack", CARRIER_1, null, 0);
        assertEquals(t.loadKey(), new ActiveFile.Tile("A", "A.mcpack", CARRIER_1, CARRIER_2, 0).loadKey(), "carrier doesn't matter");
        assertNotEquals(t.loadKey(), new ActiveFile.Tile("A", "A.mcpack", CARRIER_1, null, 1).loadKey());
        assertNotEquals(t.loadKey(), new ActiveFile.Tile("A", "A.mcpack", CARRIER_2, null, 0).loadKey());
        assertNotEquals(t.loadKey(), new ActiveFile.Tile("B", "A.mcpack", CARRIER_1, null, 0).loadKey());
    }

    @Test
    void poolSizeConfig() {
        assertEquals(32, SlotPacks.poolSize(null));
        assertEquals(32, SlotPacks.poolSize("lots"));
        assertEquals(8, SlotPacks.poolSize(" 8 "));
        assertEquals(1, SlotPacks.poolSize("0"));
        assertEquals(256, SlotPacks.poolSize("9999"));
    }
}
