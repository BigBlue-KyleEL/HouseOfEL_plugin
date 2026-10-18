package com.houseofel.blueprint;

import org.junit.jupiter.api.Test;

import java.util.List;

import static com.houseofel.blueprint.PlacementsParserTest.file;
import static com.houseofel.blueprint.PlacementsParserTest.placement;
import static org.junit.jupiter.api.Assertions.*;

class BlueprintSelectorTest {

    static final String TILES = """
            {"tiles": {
              "SnowyIsland_A2_T01": {"origin": [745, 40, -5325], "size": [64, 71, 64],
                "dimension": "minecraft:overworld", "pack": "SnowyIsland_A2_T01.blueprint.mcpack",
                "packUuid": "d5f0cdf6-a3e2-4a37-93db-09ba3a85586f"},
              "SnowyIsland_A2_T02": {"origin": [809, 40, -5325], "size": [64, 71, 64],
                "dimension": "minecraft:overworld", "pack": "SnowyIsland_A2_T02.blueprint.mcpack",
                "packUuid": "94383191-31e0-4252-888b-7e063a5935a3"}
            }}
            """;
    static final TileCatalog CATALOG = TileCatalog.parse(TILES);

    static final String T01 = placement("SnowyIsland_A2_T01", 745, 40, -5325);
    static final String T02 = placement("SnowyIsland_A2_T02", 809, 40, -5325);

    static List<Placement> read(String... placements) {
        return PlacementsParser.parse(file(placements)).placements();
    }

    @Test
    void tileCatalogParsesAndCentres() {
        Tile t = CATALOG.get("SnowyIsland_A2_T01");
        assertEquals(2, CATALOG.size());
        assertEquals("SnowyIsland_A2_T01.blueprint.mcpack", t.pack());
        assertEquals("d5f0cdf6-a3e2-4a37-93db-09ba3a85586f", t.packUuid());
        assertEquals(777.0, t.centreX());
        assertEquals(75.5, t.centreY());
        assertEquals(-5293.0, t.centreZ());
    }

    @Test
    void tileCatalogSkipsBadEntries() {
        TileCatalog c = TileCatalog.parse("""
                {"tiles": {
                  "Good": {"origin": [0, 0, 0], "size": [1, 1, 1]},
                  "NoSize": {"origin": [0, 0, 0]},
                  "Escape": {"origin": [0, 0, 0], "size": [1, 1, 1], "pack": "../evil.mcpack"}
                }}
                """);
        assertEquals(1, c.size());
        assertEquals(2, c.problems().size());
        assertEquals("minecraft:overworld", c.get("Good").dimension());
        assertThrows(IllegalArgumentException.class, () -> TileCatalog.parse("{\"tiles\": [1]}"));
        assertThrows(IllegalArgumentException.class, () -> TileCatalog.parse("{"));
    }

    @Test
    void matchingTileActivatesWithoutWarnings() {
        BlueprintSelector s = new BlueprintSelector();
        BlueprintSelector.Decision d = s.update(read(T01), CATALOG);
        assertTrue(d.tileChanged());
        assertEquals("SnowyIsland_A2_T01", d.tile().id());
        assertNull(d.previousTileId());
        assertTrue(d.warnings().isEmpty());
        assertEquals("SnowyIsland_A2_T01", s.activeTileId());
    }

    @Test
    void unknownPlacementsAreIgnored() {
        BlueprintSelector s = new BlueprintSelector();
        BlueprintSelector.Decision d = s.update(PlacementsParser.parse(PlacementsParserTest.REAL).placements(), CATALOG);
        assertFalse(d.changed());
        assertNull(d.tile());
        assertEquals(List.of("Unnamed"), d.ignoredNames());
        assertNull(s.activeTileId());
    }

    @Test
    void sameReadAgainChangesNothing() {
        BlueprintSelector s = new BlueprintSelector();
        s.update(read(T01), CATALOG);
        BlueprintSelector.Decision d = s.update(read(T01), CATALOG);
        assertFalse(d.changed());
        assertTrue(d.warnings().isEmpty());
    }

    @Test
    void originMismatchStillActivatesButWarns() {
        BlueprintSelector s = new BlueprintSelector();
        BlueprintSelector.Decision d = s.update(read(placement("SnowyIsland_A2_T01", 745, 41, -5325)), CATALOG);
        assertTrue(d.tileChanged());
        assertEquals("SnowyIsland_A2_T01", d.tile().id());
        assertEquals(1, d.warnings().size());
        assertTrue(d.warnings().getFirst().contains("745 41 -5325"));
        assertTrue(d.warnings().getFirst().contains("745 40 -5325"));
    }

    @Test
    void rotationAndDimensionMismatchWarn() {
        BlueprintSelector s = new BlueprintSelector();
        BlueprintSelector.Decision d = s.update(
                read(placement("SnowyIsland_A2_T01", 745, 40, -5325, "CLOCKWISE_90", "minecraft:the_nether")), CATALOG);
        assertEquals(2, d.warnings().size());
    }

    @Test
    void duplicatesCountAsOneAndPreferTheExactOrigin() {
        BlueprintSelector s = new BlueprintSelector();
        BlueprintSelector.Decision d = s.update(read(
                placement("SnowyIsland_A2_T01", 745, 40, -5328),
                placement("SnowyIsland_A2_T01", 745, 40, -5325)), CATALOG);
        assertEquals("SnowyIsland_A2_T01", d.tile().id());
        assertEquals(-5325, d.placement().z());
        assertEquals(1, d.duplicates());
        // One note about the duplicate, no origin warning since one copy is exact.
        assertEquals(1, d.warnings().size());
        assertTrue(d.warnings().getFirst().contains("2 times"));

        // Removing one duplicate leaves the tile active, no tile change.
        BlueprintSelector.Decision after = s.update(read(placement("SnowyIsland_A2_T01", 745, 40, -5325)), CATALOG);
        assertFalse(after.tileChanged());
        assertEquals("SnowyIsland_A2_T01", s.activeTileId());
    }

    @Test
    void newestShareWins() {
        BlueprintSelector s = new BlueprintSelector();
        s.update(read(T01), CATALOG);
        // T02 is appended after T01 is already active -> T02 wins, T01 superseded.
        BlueprintSelector.Decision d = s.update(read(T01, T02), CATALOG);
        assertTrue(d.tileChanged());
        assertEquals("SnowyIsland_A2_T02", d.tile().id());
        assertEquals("SnowyIsland_A2_T01", d.supersededTileId());

        // Even if the file lists T02 first, it is still the newer one.
        assertFalse(s.update(read(T02, T01), CATALOG).changed());
        assertEquals("SnowyIsland_A2_T02", s.activeTileId());

        // Unsharing T02 falls back to T01, which is still shared.
        BlueprintSelector.Decision back = s.update(read(T01), CATALOG);
        assertEquals("SnowyIsland_A2_T01", back.tile().id());
        assertNull(back.supersededTileId());
    }

    @Test
    void reShareMakesATileNewestAgain() {
        BlueprintSelector s = new BlueprintSelector();
        s.update(read(T01), CATALOG);
        s.update(read(T01, T02), CATALOG);
        s.update(read(T02), CATALOG);          // T01 unshared
        BlueprintSelector.Decision d = s.update(read(T02, T01), CATALOG);   // T01 shared again
        assertEquals("SnowyIsland_A2_T01", d.tile().id());
    }

    @Test
    void unshareDeactivates() {
        BlueprintSelector s = new BlueprintSelector();
        s.update(read(T01), CATALOG);
        BlueprintSelector.Decision d = s.update(List.of(), CATALOG);
        assertTrue(d.tileChanged());
        assertNull(d.tile());
        assertEquals("SnowyIsland_A2_T01", d.previousTileId());
        assertNull(s.activeTileId());
    }

    @Test
    void movedPlacementIsAPlacementChangeWithFreshWarnings() {
        BlueprintSelector s = new BlueprintSelector();
        s.update(read(T01), CATALOG);
        BlueprintSelector.Decision d = s.update(read(placement("SnowyIsland_A2_T01", 700, 40, -5325)), CATALOG);
        assertFalse(d.tileChanged());
        assertTrue(d.placementChanged());
        assertEquals(1, d.warnings().size());
    }

    @Test
    void restoredTileStaysActiveAfterRestart() {
        BlueprintSelector s = new BlueprintSelector();
        s.restore("SnowyIsland_A2_T01");
        // File order would make T02 newest, but T01 was the active one before the restart.
        BlueprintSelector.Decision d = s.update(read(T01, T02), CATALOG);
        assertFalse(d.tileChanged());
        assertEquals("SnowyIsland_A2_T01", s.activeTileId());
    }

    @Test
    void restoredTileThatIsGoneHandsOverToTheSharedOne() {
        BlueprintSelector s = new BlueprintSelector();
        s.restore("SnowyIsland_A2_T01");
        BlueprintSelector.Decision d = s.update(read(T02), CATALOG);
        assertTrue(d.tileChanged());
        assertEquals("SnowyIsland_A2_T02", d.tile().id());
        assertNull(d.supersededTileId());
    }

    @Test
    void clearDismissesUntilReshared() {
        BlueprintSelector s = new BlueprintSelector();
        s.update(read(T01), CATALOG);
        s.dismissActive();
        BlueprintSelector.Decision d = s.update(s.lastPlacements(), CATALOG);
        assertTrue(d.tileChanged());
        assertNull(d.tile());
        assertFalse(s.update(read(T01), CATALOG).changed());   // still dismissed
        s.update(List.of(), CATALOG);                            // unshared
        assertEquals("SnowyIsland_A2_T01", s.update(read(T01), CATALOG).tile().id());   // shared again
    }

    @Test
    void reloadClearsDismissal() {
        BlueprintSelector s = new BlueprintSelector();
        s.update(read(T01), CATALOG);
        s.dismissActive();
        s.update(s.lastPlacements(), CATALOG);
        s.clearDismissed();
        assertEquals("SnowyIsland_A2_T01", s.update(read(T01), CATALOG).tile().id());
    }
}
