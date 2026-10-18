package com.houseofel.blueprint;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PlacementsParserTest {

    /** Shape copied from the dev server's SyncmaticaPaper 0.2.0 placements.json (2026-09-16 share). */
    static final String REAL = """
            {
              "placements": [
                {
                  "id": "e97ca240-60b3-49f0-826f-136fcade0caa",
                  "hash": "0e318628-dd20-3acf-ade0-a25fa1928f75",
                  "file_name": "Remembrance_2.litematic",
                  "display_name": "Unnamed",
                  "owner": {"uuid": "f6c428a0-97bc-4552-bca2-02727226421d", "name": "BigBlue0527"},
                  "origin": {"position": [-197, 74, -257], "dimension": "minecraft:overworld"},
                  "rotation": "NONE",
                  "mirror": "NONE",
                  "litematicVersion": 7,
                  "dataVersion": 4790
                }
              ]
            }
            """;

    static String placement(String name, int x, int y, int z) {
        return placement(name, x, y, z, "NONE", "minecraft:overworld");
    }

    static String placement(String name, int x, int y, int z, String rotation, String dimension) {
        return """
                {"id": "%s", "file_name": "%s.litematic", "display_name": "%s",
                 "owner": {"uuid": "f6c428a0-97bc-4552-bca2-02727226421d", "name": "BigBlue0527"},
                 "origin": {"position": [%d, %d, %d], "dimension": "%s"},
                 "rotation": "%s", "mirror": "NONE"}
                """.formatted(name + "-" + x, name, name, x, y, z, dimension, rotation);
    }

    static String file(String... placements) {
        return "{\"placements\": [" + String.join(",", placements) + "]}";
    }

    @Test
    void readsTheRealShape() {
        PlacementsParser.Result r = PlacementsParser.parse(REAL);
        assertTrue(r.ok());
        assertEquals(1, r.placements().size());
        Placement p = r.placements().getFirst();
        assertEquals("Unnamed", p.displayName());
        assertEquals("Remembrance_2.litematic", p.fileName());
        assertEquals(-197, p.x());
        assertEquals(74, p.y());
        assertEquals(-257, p.z());
        assertEquals("minecraft:overworld", p.dimension());
        assertEquals("NONE", p.rotation());
        assertEquals("NONE", p.mirror());
        assertEquals("BigBlue0527", p.ownerName());
        assertEquals("f6c428a0-97bc-4552-bca2-02727226421d", p.ownerUuid());
    }

    @Test
    void partialWritesAreNotOk() {
        assertFalse(PlacementsParser.parse("").ok());
        assertFalse(PlacementsParser.parse("   ").ok());
        assertFalse(PlacementsParser.parse(null).ok());
        assertFalse(PlacementsParser.parse(REAL.substring(0, REAL.length() / 2)).ok());
        assertFalse(PlacementsParser.parse("[]").ok());
        assertFalse(PlacementsParser.parse("{\"placements\": 5}").ok());
    }

    @Test
    void emptyListAndMissingKeyMeanNoPlacements() {
        PlacementsParser.Result empty = PlacementsParser.parse("{\"placements\": []}");
        assertTrue(empty.ok());
        assertTrue(empty.placements().isEmpty());
        PlacementsParser.Result missing = PlacementsParser.parse("{}");
        assertTrue(missing.ok());
        assertTrue(missing.placements().isEmpty());
    }

    @Test
    void malformedEntriesAreSkippedOthersKept() {
        String json = file(
                placement("SnowyIsland_A2_T01", 745, 40, -5325),
                "{\"display_name\": \"NoOrigin\"}",
                "{\"display_name\": \"BadPos\", \"origin\": {\"position\": [1, 2]}}",
                "{\"display_name\": \"Words\", \"origin\": {\"position\": [\"a\", 2, 3]}}",
                "\"not an object\"",
                "{\"origin\": {\"position\": [1, 2, 3]}}");
        PlacementsParser.Result r = PlacementsParser.parse(json);
        assertTrue(r.ok());
        assertEquals(1, r.placements().size());
        assertEquals(5, r.skipped());
    }

    @Test
    void missingOptionalFieldsGetDefaults() {
        PlacementsParser.Result r = PlacementsParser.parse(
                "{\"placements\": [{\"display_name\": \"X\", \"origin\": {\"position\": [1, 2, 3]}, \"futureField\": {}}]}");
        Placement p = r.placements().getFirst();
        assertEquals("minecraft:overworld", p.dimension());
        assertEquals("NONE", p.rotation());
        assertEquals("NONE", p.mirror());
        assertNull(p.ownerUuid());
        assertTrue(p.isUnrotated());
    }

    @Test
    void duplicatesAreAllReturned() {
        PlacementsParser.Result r = PlacementsParser.parse(file(
                placement("SnowyIsland_A2_T01", 745, 40, -5325),
                placement("SnowyIsland_A2_T01", 745, 40, -5328)));
        assertEquals(2, r.placements().size());
    }
}
