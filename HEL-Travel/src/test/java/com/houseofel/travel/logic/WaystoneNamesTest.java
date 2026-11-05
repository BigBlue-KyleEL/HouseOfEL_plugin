package com.houseofel.travel.logic;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WaystoneNamesTest {
    // shape of `data get storage pk:common temp.targeted_waystone` (plain text), with a decoy nested name
    private static final String STORAGE = "Storage pk:common has the following contents: {id: 7, variant: \"mossy\", "
            + "render_item: {id: \"minecraft:player_head\", components: {\"minecraft:profile\": {name: \"textures\"}}}, "
            + "name: {text: \"Grandma's Farm\", color: \"gold\"}, facing: \"south\", visibility: \"discover\", "
            + "location: {x: 120, y: 64, z: -33, dimension: \"minecraft:overworld\"}}";

    @Test void readsTheClickedWaystoneFromStorage() {
        WaystoneNames.Waystone w = WaystoneNames.parseStorage(STORAGE);
        assertNotNull(w);
        assertEquals("Grandma's Farm", w.name()); // not the nested "textures"
        assertEquals("minecraft:overworld", w.dimension());
        assertEquals(120, w.x());
        assertEquals(64, w.y());
        assertEquals(-33, w.z());
    }

    @Test void readsPlainStringAndExtraListNames() {
        assertEquals("Home", WaystoneNames.nameOf("{name: \"Home\", location: {x: 1}}"));
        assertEquals("Nether Hub", WaystoneNames.nameOf("{name: {text: \"\", extra: [{text: \"Nether \"}, "
                + "{text: \"Hub\", bold: 1b}]}}"));
        assertEquals("It's mine", WaystoneNames.nameOf("{name: {text: 'It\\'s mine'}}"));
        assertNull(WaystoneNames.nameOf("{name: {text: \"   \"}}"));
        assertNull(WaystoneNames.nameOf("{id: 3}"));
    }

    @Test void storageWithoutLocationIsRejected() {
        assertNull(WaystoneNames.parseStorage("Found no elements matching temp.targeted_waystone"));
        assertNull(WaystoneNames.parseStorage(null));
        assertNull(WaystoneNames.parseStorage("{name: \"x\", location: {x: 1, z: 2}}"));
    }

    @Test void landingSpotMatchesItsWaystoneOnly() {
        WaystoneNames.Waystone w = WaystoneNames.parseStorage(STORAGE);
        // datapack lands 1 block south of the centre (facing south): 120.5, 64.5, -31.5
        assertTrue(WaystoneNames.matches(w, "minecraft:overworld", 120.5, 64.5, -31.5));
        // two blocks with a companion
        assertTrue(WaystoneNames.matches(w, "minecraft:overworld", 120.5, 64.5, -30.5));
        assertFalse(WaystoneNames.matches(w, "minecraft:the_nether", 120.5, 64.5, -31.5));
        assertFalse(WaystoneNames.matches(w, "minecraft:overworld", 140.5, 64.5, -31.5));
        assertFalse(WaystoneNames.matches(w, "minecraft:overworld", 120.5, 90, -31.5));
    }

    @Test void cacheLookupPicksTheClosestMatchingWaystone() {
        String json = """
                {"last_updated":"2026-11-05","waystone_count":3,"waystones":[
                  {"id":1,"x":0,"y":64,"z":0,"dimension":"minecraft:overworld","variant":"stone","name":"Spawn"},
                  {"id":2,"x":2,"y":64,"z":0,"dimension":"minecraft:overworld","variant":"stone","name":"Spawn East"},
                  {"id":3,"x":0,"y":64,"z":0,"dimension":"minecraft:the_nether","variant":"nether","name":"Nether Spawn"}
                ]}""";
        List<WaystoneNames.Waystone> all = WaystoneNames.parseCache(json);
        assertEquals(3, all.size());
        assertEquals("Spawn", WaystoneNames.lookup(all, "minecraft:overworld", 0.5, 64.5, -0.5));
        assertEquals("Spawn East", WaystoneNames.lookup(all, "minecraft:overworld", 2.5, 64.5, -0.5));
        assertEquals("Nether Spawn", WaystoneNames.lookup(all, "minecraft:the_nether", 0.5, 64.5, -0.5));
        assertNull(WaystoneNames.lookup(all, "minecraft:overworld", 500, 64, 500));
    }

    @Test void brokenCacheGivesNoNames() {
        assertTrue(WaystoneNames.parseCache("not json").isEmpty());
        assertTrue(WaystoneNames.parseCache("{\"waystones\": 5}").isEmpty());
        assertTrue(WaystoneNames.parseCache("{\"waystones\": [{\"x\": 1}]}").isEmpty());
    }
}
