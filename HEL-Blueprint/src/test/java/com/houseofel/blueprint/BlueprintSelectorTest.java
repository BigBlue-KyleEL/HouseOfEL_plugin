package com.houseofel.blueprint;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static com.houseofel.blueprint.PlacementsParserTest.file;
import static com.houseofel.blueprint.PlacementsParserTest.placement;
import static org.junit.jupiter.api.Assertions.*;

class BlueprintSelectorTest {

    static final String T01_JSON = """
              "SnowyIsland_A2_T01": {"origin": [745, 40, -5325], "size": [64, 71, 64],
                "dimension": "minecraft:overworld", "pack": "SnowyIsland_A2_T01.blueprint.mcpack",
                "packUuid": "d5f0cdf6-a3e2-4a37-93db-09ba3a85586f"}""";
    static final String T02_JSON = """
              "SnowyIsland_A2_T02": {"origin": [809, 40, -5325], "size": [64, 71, 64],
                "dimension": "minecraft:overworld", "pack": "SnowyIsland_A2_T02.blueprint.mcpack",
                "packUuid": "94383191-31e0-4252-888b-7e063a5935a3"}""";
    static final String TILES = "{\"tiles\": {" + T01_JSON + "," + T02_JSON + "}}";
    static final TileCatalog CATALOG = TileCatalog.parse(TILES);
    static final TileCatalog ONLY_T01 = TileCatalog.parse("{\"tiles\": {" + T01_JSON + "}}");

    static final String T01 = placement("SnowyIsland_A2_T01", 745, 40, -5325);
    static final String T02 = placement("SnowyIsland_A2_T02", 809, 40, -5325);

    static List<Placement> read(String... placements) {
        return PlacementsParser.parse(file(placements)).placements();
    }

    static List<String> activeIds(BlueprintSelector s) {
        return s.active().stream().map(a -> a.tile().id()).toList();
    }

    static List<String> ids(List<Tile> tiles) {
        return tiles.stream().map(Tile::id).toList();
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
        assertEquals(List.of("SnowyIsland_A2_T01"), ids(d.started()));
        assertTrue(d.ended().isEmpty());
        assertTrue(d.warnings().isEmpty());
        assertEquals(List.of("SnowyIsland_A2_T01"), activeIds(s));
        assertTrue(s.isActive("SnowyIsland_A2_T01"));
    }

    @Test
    void unknownPlacementsAreIgnored() {
        BlueprintSelector s = new BlueprintSelector();
        BlueprintSelector.Decision d = s.update(PlacementsParser.parse(PlacementsParserTest.REAL).placements(), CATALOG);
        assertFalse(d.changed());
        assertEquals(List.of("Unnamed"), d.ignoredNames());
        assertTrue(s.active().isEmpty());
    }

    @Test
    void sameReadAgainChangesNothing() {
        BlueprintSelector s = new BlueprintSelector();
        s.update(read(T01, T02), CATALOG);
        BlueprintSelector.Decision d = s.update(read(T01, T02), CATALOG);
        assertFalse(d.changed());
        assertTrue(d.warnings().isEmpty());
    }

    @Test
    void twoSharedTilesAreBothActive() {
        BlueprintSelector s = new BlueprintSelector();
        BlueprintSelector.Decision d = s.update(read(T01, T02), CATALOG);
        assertEquals(List.of("SnowyIsland_A2_T01", "SnowyIsland_A2_T02"), ids(d.started()));
        assertEquals(List.of("SnowyIsland_A2_T01", "SnowyIsland_A2_T02"), activeIds(s));
    }

    @Test
    void secondShareAddsWithoutTouchingTheFirst() {
        BlueprintSelector s = new BlueprintSelector();
        s.update(read(T01), CATALOG);
        BlueprintSelector.Decision d = s.update(read(T01, T02), CATALOG);
        assertEquals(List.of("SnowyIsland_A2_T02"), ids(d.started()));
        assertTrue(d.ended().isEmpty());
        assertTrue(d.redefined().isEmpty());
        assertTrue(d.moved().isEmpty());
        // File order doesn't matter.
        assertFalse(s.update(read(T02, T01), CATALOG).changed());
        assertEquals(2, s.active().size());
    }

    @Test
    void unshareOneEndsOnlyThatTile() {
        BlueprintSelector s = new BlueprintSelector();
        s.update(read(T01, T02), CATALOG);
        BlueprintSelector.Decision d = s.update(read(T02), CATALOG);
        assertEquals(List.of("SnowyIsland_A2_T01"), d.ended());
        assertTrue(d.started().isEmpty());
        assertEquals(List.of("SnowyIsland_A2_T02"), activeIds(s));

        BlueprintSelector.Decision none = s.update(List.of(), CATALOG);
        assertEquals(List.of("SnowyIsland_A2_T02"), none.ended());
        assertTrue(s.active().isEmpty());
    }

    @Test
    void reShareStartsTheTileAgain() {
        BlueprintSelector s = new BlueprintSelector();
        s.update(read(T01, T02), CATALOG);
        s.update(read(T02), CATALOG);
        BlueprintSelector.Decision d = s.update(read(T02, T01), CATALOG);
        assertEquals(List.of("SnowyIsland_A2_T01"), ids(d.started()));
    }

    @Test
    void originMismatchStillActivatesButWarns() {
        BlueprintSelector s = new BlueprintSelector();
        BlueprintSelector.Decision d = s.update(read(placement("SnowyIsland_A2_T01", 745, 41, -5325)), CATALOG);
        assertEquals(List.of("SnowyIsland_A2_T01"), ids(d.started()));
        List<String> w = d.warnings().get("SnowyIsland_A2_T01");
        assertEquals(1, w.size());
        assertTrue(w.getFirst().contains("745 41 -5325"));
        assertTrue(w.getFirst().contains("745 40 -5325"));
    }

    @Test
    void dimensionMismatchWarnsButRotationAloneDoesNot() {
        BlueprintSelector s = new BlueprintSelector();
        BlueprintSelector.Decision d = s.update(
                read(placement("SnowyIsland_A2_T01", 745, 40, -5325, "CLOCKWISE_90", "minecraft:the_nether")), CATALOG);
        List<String> w = d.warnings().get("SnowyIsland_A2_T01");
        assertEquals(1, w.size(), "rotation is built into the hologram now: " + w);
        assertTrue(w.getFirst().contains("the_nether"));
    }

    @Test
    void rotatedShareAtTheCornerItWasTurnedAroundDoesNotWarn() {
        // Witch's Reach, CLOCKWISE_180 at 1704 69 -5850: share-sync's tile box is 1672..1704 x, -5886..-5850 z.
        TileCatalog witch = TileCatalog.parse("""
                {"tiles": {"Witch's Reach": {"origin": [1672, 69, -5886], "size": [33, 34, 37],
                  "dimension": "minecraft:overworld", "pack": "Witch_s_Reach.blueprint.mcpack"}}}""");
        BlueprintSelector s = new BlueprintSelector();
        BlueprintSelector.Decision d = s.update(read(placement("Witch's Reach", 1704, 69, -5850, "CLOCKWISE_180", "minecraft:overworld")), witch);
        assertEquals(List.of("Witch's Reach"), ids(d.started()));
        assertTrue(d.warnings().isEmpty(), d.warnings().toString());
        assertTrue(BlueprintSelector.fits(witch.get("Witch's Reach"), s.active("Witch's Reach").placement()));
    }

    @Test
    void rotatedShareAwayFromEveryCornerStillWarnsAndSaysSo() {
        BlueprintSelector s = new BlueprintSelector();
        BlueprintSelector.Decision d = s.update(
                read(placement("SnowyIsland_A2_T01", 760, 40, -5325, "CLOCKWISE_90", "minecraft:overworld")), CATALOG);
        List<String> w = d.warnings().get("SnowyIsland_A2_T01");
        assertEquals(1, w.size());
        assertTrue(w.getFirst().contains("760 40 -5325 (CLOCKWISE_90/NONE)"), w.getFirst());
        assertFalse(w.getFirst().contains("always unrotated"));
    }

    @Test
    void unrotatedShareStillHasToStartAtTheMinCorner() {
        Tile t = CATALOG.get("SnowyIsland_A2_T01");
        assertTrue(BlueprintSelector.fits(t, read(placement("SnowyIsland_A2_T01", 745, 40, -5325)).getFirst()));
        // The far corner is fine only for a rotated share.
        assertFalse(BlueprintSelector.fits(t, read(placement("SnowyIsland_A2_T01", 808, 40, -5262)).getFirst()));
        assertTrue(BlueprintSelector.fits(t, read(placement("SnowyIsland_A2_T01", 808, 40, -5262, "CLOCKWISE_180", "minecraft:overworld")).getFirst()));
    }

    @Test
    void warningsStayWithTheirOwnTile() {
        BlueprintSelector s = new BlueprintSelector();
        BlueprintSelector.Decision d = s.update(read(T01, placement("SnowyIsland_A2_T02", 800, 40, -5325)), CATALOG);
        assertEquals(Map.of("SnowyIsland_A2_T02", d.warnings().get("SnowyIsland_A2_T02")), d.warnings());
    }

    @Test
    void duplicatesCountAsOneAndPreferTheExactOrigin() {
        BlueprintSelector s = new BlueprintSelector();
        BlueprintSelector.Decision d = s.update(read(
                placement("SnowyIsland_A2_T01", 745, 40, -5328),
                placement("SnowyIsland_A2_T01", 745, 40, -5325)), CATALOG);
        assertEquals(List.of("SnowyIsland_A2_T01"), ids(d.started()));
        assertEquals(-5325, s.active("SnowyIsland_A2_T01").placement().z());
        assertEquals(Map.of("SnowyIsland_A2_T01", 1), d.duplicates());
        // One note about the duplicate, no origin warning since one copy is exact.
        List<String> w = d.warnings().get("SnowyIsland_A2_T01");
        assertEquals(1, w.size());
        assertTrue(w.getFirst().contains("2 times"));

        // Removing one duplicate leaves the tile active, nothing changes.
        BlueprintSelector.Decision after = s.update(read(placement("SnowyIsland_A2_T01", 745, 40, -5325)), CATALOG);
        assertFalse(after.changed());
        assertTrue(s.isActive("SnowyIsland_A2_T01"));
    }

    @Test
    void lastDuplicateUnsharedEndsTheTile() {
        BlueprintSelector s = new BlueprintSelector();
        s.update(read(T01, T01), CATALOG);
        assertFalse(s.update(read(T01), CATALOG).changed());
        assertEquals(List.of("SnowyIsland_A2_T01"), s.update(List.of(), CATALOG).ended());
    }

    @Test
    void movedPlacementIsAMoveWithFreshWarnings() {
        BlueprintSelector s = new BlueprintSelector();
        s.update(read(T01, T02), CATALOG);
        BlueprintSelector.Decision d = s.update(read(placement("SnowyIsland_A2_T01", 700, 40, -5325), T02), CATALOG);
        assertTrue(d.started().isEmpty());
        assertEquals(List.of("SnowyIsland_A2_T01"), ids(d.moved()));
        assertEquals(1, d.warnings().get("SnowyIsland_A2_T01").size());
    }

    @Test
    void tileAddedToTilesJsonWhileSharedActivates() {
        BlueprintSelector s = new BlueprintSelector();
        BlueprintSelector.Decision before = s.update(read(T01, T02), ONLY_T01);
        assertEquals(List.of("SnowyIsland_A2_T01"), ids(before.started()));
        assertEquals(List.of("SnowyIsland_A2_T02"), before.ignoredNames());

        // tiles.json reloaded with T02 added; placements unchanged.
        BlueprintSelector.Decision after = s.update(s.lastPlacements(), CATALOG);
        assertEquals(List.of("SnowyIsland_A2_T02"), ids(after.started()));
        assertTrue(after.ended().isEmpty());
        assertTrue(after.redefined().isEmpty());
        assertEquals(2, s.active().size());
    }

    @Test
    void tileRemovedFromTilesJsonEnds() {
        BlueprintSelector s = new BlueprintSelector();
        s.update(read(T01, T02), CATALOG);
        BlueprintSelector.Decision d = s.update(s.lastPlacements(), ONLY_T01);
        assertEquals(List.of("SnowyIsland_A2_T02"), d.ended());
        assertEquals(List.of("SnowyIsland_A2_T01"), activeIds(s));
    }

    @Test
    void changedTileEntryIsRedefined() {
        BlueprintSelector s = new BlueprintSelector();
        s.update(read(T01), CATALOG);
        TileCatalog newPack = TileCatalog.parse(TILES.replace("d5f0cdf6-a3e2-4a37-93db-09ba3a85586f",
                "aaaaaaaa-a3e2-4a37-93db-09ba3a85586f"));
        BlueprintSelector.Decision d = s.update(s.lastPlacements(), newPack);
        assertEquals(List.of("SnowyIsland_A2_T01"), ids(d.redefined()));
        assertEquals("aaaaaaaa-a3e2-4a37-93db-09ba3a85586f", s.active("SnowyIsland_A2_T01").tile().packUuid());
        assertTrue(d.started().isEmpty());
        // Re-reading the same catalog is quiet again.
        assertFalse(s.update(s.lastPlacements(), newPack).changed());
    }

    @Test
    void clearDismissesUntilReshared() {
        BlueprintSelector s = new BlueprintSelector();
        s.update(read(T01, T02), CATALOG);
        s.dismiss(List.of("SnowyIsland_A2_T01"));
        BlueprintSelector.Decision d = s.update(s.lastPlacements(), CATALOG);
        assertEquals(List.of("SnowyIsland_A2_T01"), d.ended());
        assertEquals(List.of("SnowyIsland_A2_T02"), activeIds(s));
        assertFalse(s.update(read(T01, T02), CATALOG).changed());   // still dismissed
        s.update(read(T02), CATALOG);                                 // unshared
        assertEquals(List.of("SnowyIsland_A2_T01"), ids(s.update(read(T01, T02), CATALOG).started()));   // shared again
    }

    @Test
    void reloadClearsDismissal() {
        BlueprintSelector s = new BlueprintSelector();
        s.update(read(T01), CATALOG);
        s.dismiss(List.of("SnowyIsland_A2_T01"));
        s.update(s.lastPlacements(), CATALOG);
        s.clearDismissed();
        assertEquals(List.of("SnowyIsland_A2_T01"), ids(s.update(read(T01), CATALOG).started()));
    }

    @Test
    void controlsTargetTheTileYouAreInElseTheNearest() {
        BlueprintSelector s = new BlueprintSelector();
        s.update(read(T01, T02), CATALOG);
        String ow = "minecraft:overworld";
        // Inside T02 (x 809..873).
        assertEquals("SnowyIsland_A2_T02", HELBlueprint.nearest(s.active(), ow, 820, 60, -5300).id());
        // Inside T01 (x 745..809).
        assertEquals("SnowyIsland_A2_T01", HELBlueprint.nearest(s.active(), ow, 750, 60, -5300).id());
        // Outside both, closer to T01's west edge.
        assertEquals("SnowyIsland_A2_T01", HELBlueprint.nearest(s.active(), ow, 600, 60, -5300).id());
        // Outside both, closer to T02's east edge.
        assertEquals("SnowyIsland_A2_T02", HELBlueprint.nearest(s.active(), ow, 1000, 60, -5300).id());
        // Another world has none.
        assertNull(HELBlueprint.nearest(s.active(), "minecraft:the_nether", 820, 60, -5300));
        // Only T01 active: always T01.
        s.update(read(T01), CATALOG);
        assertEquals("SnowyIsland_A2_T01", HELBlueprint.nearest(s.active(), ow, 1000, 60, -5300).id());
    }

    @Test
    void packKeyChangesWithThePackVersion() {
        Tile t = CATALOG.get("SnowyIsland_A2_T01");
        ActiveState.Entry slot3 = ActiveState.Entry.of(t, null, java.time.Instant.EPOCH, 3);
        assertEquals("SnowyIsland_A2_T01.blueprint.mcpack|d5f0cdf6-a3e2-4a37-93db-09ba3a85586f|3", HELBlueprint.packKey(t, slot3));
        assertNotEquals(HELBlueprint.packKey(t, slot3), HELBlueprint.packKey(t, slot3.withSlot(4)), "a new slot needs a rejoin too");
        assertNull(HELBlueprint.packKey(t, slot3.withSlot(null)), "no slot, nothing to see");
        assertNull(HELBlueprint.packKey(t, null));
        assertNull(HELBlueprint.packKey(new Tile("X", 0, 0, 0, 1, 1, 1, "minecraft:overworld", null, null), slot3));
    }
}
