package com.houseofel.blueprintext;

import org.junit.jupiter.api.Test;

import java.io.StringReader;
import java.util.List;
import java.util.Properties;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class AllowedTilesTest {

    private static ActiveFile.Tile tile(String id, int slot) {
        return new ActiveFile.Tile(id, id + ".mcpack", null, null, slot);
    }

    @Test
    void namesWithSpacesApostrophesAndCommasSurviveARealPropertiesFile() throws Exception {
        Properties p = new Properties();
        p.load(new StringReader("skip-allow-tiles=NightShade Spore | Witch's Reach|Tower, the Big One\n"));
        AllowedTiles a = AllowedTiles.parse(p.getProperty("skip-allow-tiles"));
        assertEquals(3, a.ids().size());
        assertTrue(a.allows("NightShade Spore"));
        assertTrue(a.allows("Witch's Reach"));
        assertTrue(a.allows("Tower, the Big One"));
        assertTrue(a.allows("nightshade spore"));
        assertFalse(a.allows("NightShade"));
        assertFalse(a.allows("Tower"));
        assertFalse(a.allows(null));
    }

    @Test
    void missingOrEmptyAllowsNothing() {
        for (String v : new String[]{null, "", "  ", "|", " | "}) {
            AllowedTiles a = AllowedTiles.parse(v);
            assertTrue(a.isEmpty(), "'" + v + "'");
            assertTrue(a.of(List.of(tile("NightShade Spore", 0))).isEmpty());
        }
    }

    @Test
    void onlyAllowedTilesThatAreActiveAreLeft() {
        List<ActiveFile.Tile> active = List.of(tile("NightShade Spore", 0), tile("Potted Garden", 1));
        assertEquals(List.of(active.get(0)), AllowedTiles.parse("NightShade Spore|Witch's Reach").of(active));
        assertEquals(List.of(), AllowedTiles.parse("Witch's Reach").of(active));
        assertEquals(Set.of("nightshade spore"), AllowedTiles.parse("NightShade Spore|nightshade spore").ids());
    }
}
