package com.houseofel.blueprint;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ActiveStateTest {

    @TempDir
    Path dir;

    static final Instant T = Instant.parse("2026-10-18T12:00:00Z");
    static final Tile T01 = BlueprintSelectorTest.CATALOG.get("SnowyIsland_A2_T01");
    static final Tile T02 = BlueprintSelectorTest.CATALOG.get("SnowyIsland_A2_T02");

    @Test
    void roundTripsTwoTilesThroughTheFile() throws Exception {
        ActiveState s = ActiveState.NONE
                .with(ActiveState.Entry.of(T01, "11111111-2222-3333-4444-555555555555", T, null))
                .with(ActiveState.Entry.of(T02, null, T, null));
        Path file = dir.resolve("HEL-Blueprint").resolve("active.json");
        s.write(file, T);
        assertEquals(s, ActiveState.read(file));
        assertFalse(Files.exists(file.resolveSibling("active.json.tmp")));

        JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        JsonArray tiles = root.getAsJsonArray("tiles");
        assertEquals(2, tiles.size());
        JsonObject first = tiles.get(0).getAsJsonObject();
        assertEquals("SnowyIsland_A2_T01", first.get("tile").getAsString());
        assertEquals("SnowyIsland_A2_T01.blueprint.mcpack", first.get("pack").getAsString());
        assertEquals("d5f0cdf6-a3e2-4a37-93db-09ba3a85586f", first.get("packUuid").getAsString());
        assertEquals("11111111-2222-3333-4444-555555555555", first.get("carrierUuid").getAsString());
        assertTrue(tiles.get(1).getAsJsonObject().get("carrierUuid").isJsonNull(), "nulls are written, not dropped");
        assertEquals(T.toString(), root.get("updated").getAsString());
    }

    @Test
    void noneIsAnEmptyList() throws Exception {
        Path file = dir.resolve("active.json");
        ActiveState.NONE.write(file, T);
        JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        assertEquals(0, root.getAsJsonArray("tiles").size());
        assertEquals(ActiveState.NONE, ActiveState.read(file));
    }

    @Test
    void withReplacesInPlaceAndWithoutRemoves() {
        ActiveState s = ActiveState.NONE.with(ActiveState.Entry.of(T01, null, T, null)).with(ActiveState.Entry.of(T02, null, T, null));
        ActiveState carried = s.with(s.entry("SnowyIsland_A2_T01").withCarrier("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee"));
        assertEquals(List.of("SnowyIsland_A2_T01", "SnowyIsland_A2_T02"),
                carried.tiles().stream().map(ActiveState.Entry::tile).toList(), "order kept");
        assertEquals("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee", carried.entry("SnowyIsland_A2_T01").carrierUuid());
        assertEquals(T.toString(), carried.entry("SnowyIsland_A2_T01").since());

        ActiveState less = carried.without("SnowyIsland_A2_T01");
        assertNull(less.entry("SnowyIsland_A2_T01"));
        assertNotNull(less.entry("SnowyIsland_A2_T02"));
        assertTrue(less.without("SnowyIsland_A2_T02").isEmpty());
    }

    @Test
    void withoutCarriersKeepsTilesAndSince() {
        ActiveState s = ActiveState.NONE.with(ActiveState.Entry.of(T01, "11111111-2222-3333-4444-555555555555", T, null));
        ActiveState.Entry e = s.withoutCarriers().entry("SnowyIsland_A2_T01");
        assertNull(e.carrierUuid());
        assertEquals(T.toString(), e.since());
    }

    @Test
    void oldSingleTileFileMigratesToAListOfOne() throws Exception {
        Path file = dir.resolve("active.json");
        // Exactly what the pre-multi-tile ActiveState.toJson wrote.
        Files.writeString(file, """
                {
                  "tile": "SnowyIsland_A2_T01",
                  "pack": "SnowyIsland_A2_T01.blueprint.mcpack",
                  "packUuid": "d5f0cdf6-a3e2-4a37-93db-09ba3a85586f",
                  "carrierUuid": "11111111-2222-3333-4444-555555555555",
                  "since": "2026-10-18T12:00:00Z"
                }
                """);
        ActiveState s = ActiveState.read(file);
        assertEquals(List.of(new ActiveState.Entry("SnowyIsland_A2_T01", "SnowyIsland_A2_T01.blueprint.mcpack",
                "d5f0cdf6-a3e2-4a37-93db-09ba3a85586f", "11111111-2222-3333-4444-555555555555",
                "2026-10-18T12:00:00Z", null)), s.tiles());

        // Written back in the new format, it reads the same.
        s.write(file, T);
        assertTrue(JsonParser.parseString(Files.readString(file)).getAsJsonObject().has("tiles"));
        assertEquals(s, ActiveState.read(file));
    }

    @Test
    void oldEmptyFileMigratesToNone() {
        assertEquals(ActiveState.NONE, ActiveState.fromJson(
                "{\"tile\": null, \"pack\": null, \"packUuid\": null, \"carrierUuid\": null, \"since\": \"x\"}"));
    }

    @Test
    void duplicateAndNamelessEntriesAreDropped() {
        ActiveState s = ActiveState.fromJson("""
                {"tiles": [{"tile": "A"}, {"tile": "A", "pack": "other"}, {"pack": "x"}, 7]}
                """);
        assertEquals(1, s.tiles().size());
        assertNull(s.entry("A").pack());
    }

    // ------------------------------------------------------------------ slots

    private static ActiveState.Entry e(String tile, Integer slot) {
        return new ActiveState.Entry(tile, tile + ".blueprint.mcpack", null, null, T.toString(), slot);
    }

    private static List<Integer> slots(ActiveState s) {
        return s.tiles().stream().map(ActiveState.Entry::slot).toList();
    }

    @Test
    void newTilesGetTheLowestFreeSlot() {
        ActiveState.Slotted r = new ActiveState(List.of(e("A", null), e("B", null), e("C", null))).withSlots(32);
        assertEquals(List.of(0, 1, 2), slots(r.state()));
        assertTrue(r.skipped().isEmpty());
    }

    @Test
    void slotsAreStableAndFreedSlotsAreReused() {
        ActiveState s = new ActiveState(List.of(e("A", null), e("B", null), e("C", null))).withSlots(32).state();
        // B ends: A and C keep theirs.
        s = s.without("B").withSlots(32).state();
        assertEquals(List.of(0, 2), slots(s));
        // D arrives and takes B's old slot; nobody else moves.
        s = s.with(e("D", null)).withSlots(32).state();
        assertEquals(List.of(0, 2, 1), slots(s));
        // Re-slotting an already slotted state changes nothing, and a re-added entry keeps the slot it is given.
        assertEquals(s, s.withSlots(32).state());
        assertEquals(2, s.with(s.entry("C").withCarrier("x")).withSlots(32).state().entry("C").slot());
    }

    @Test
    void restoredSlotsAreKeptEvenWhenNotLowest() throws Exception {
        Path file = dir.resolve("active.json");
        new ActiveState(List.of(e("A", 5), e("B", 0))).write(file, T);
        ActiveState back = ActiveState.read(file).withoutCarriers();
        assertEquals(List.of(5, 0), slots(back));
        ActiveState slotted = back.with(e("C", null)).withSlots(32).state();
        assertEquals(List.of(5, 0, 1), slots(slotted));
    }

    @Test
    void fullPoolSkipsTheExtraTileWithoutTouchingOthers() {
        ActiveState.Slotted r = new ActiveState(List.of(e("A", 1), e("B", null), e("C", null))).withSlots(2);
        assertEquals(List.of("A", "B"), r.state().tiles().stream().map(ActiveState.Entry::tile).toList());
        assertEquals(List.of(1, 0), slots(r.state()));
        assertEquals(List.of("C"), r.skipped());
        // Once A ends, C fits.
        ActiveState.Slotted later = r.state().without("A").with(e("C", null)).withSlots(2);
        assertEquals(List.of(0, 1), slots(later.state()));
        assertTrue(later.skipped().isEmpty());
    }

    @Test
    void duplicateOrOutOfRangeSlotsAreReassigned() {
        ActiveState s = new ActiveState(List.of(e("A", 0), e("B", 0), e("C", 40), e("D", -1))).withSlots(4).state();
        assertEquals(List.of(0, 1, 2, 3), slots(s));
    }

    @Test
    void slotRoundTripsAndOddValuesReadAsNone() throws Exception {
        Path file = dir.resolve("active.json");
        ActiveState s = new ActiveState(List.of(e("A", 7), e("B", null)));
        s.write(file, T);
        assertEquals(s, ActiveState.read(file));
        JsonArray tiles = JsonParser.parseString(Files.readString(file)).getAsJsonObject().getAsJsonArray("tiles");
        assertEquals(7, tiles.get(0).getAsJsonObject().get("slot").getAsInt());
        assertTrue(tiles.get(1).getAsJsonObject().get("slot").isJsonNull());
        ActiveState odd = ActiveState.fromJson("""
                {"tiles": [{"tile": "A", "slot": "3"}, {"tile": "B", "slot": 1.5}, {"tile": "C", "slot": 2}]}
                """);
        assertEquals(java.util.Arrays.asList(null, null, 2), slots(odd));
    }
}
