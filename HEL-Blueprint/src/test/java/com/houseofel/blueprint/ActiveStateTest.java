package com.houseofel.blueprint;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class ActiveStateTest {

    @TempDir
    Path dir;

    @Test
    void roundTripsThroughTheFile() throws Exception {
        Tile tile = BlueprintSelectorTest.CATALOG.get("SnowyIsland_A2_T01");
        ActiveState s = ActiveState.of(tile, "11111111-2222-3333-4444-555555555555", Instant.parse("2026-10-18T12:00:00Z"));
        Path file = dir.resolve("HEL-Blueprint").resolve("active.json");
        s.write(file);
        assertEquals(s, ActiveState.read(file));
        assertFalse(Files.exists(file.resolveSibling("active.json.tmp")));

        JsonObject o = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        assertEquals("SnowyIsland_A2_T01", o.get("tile").getAsString());
        assertEquals("SnowyIsland_A2_T01.blueprint.mcpack", o.get("pack").getAsString());
        assertEquals("d5f0cdf6-a3e2-4a37-93db-09ba3a85586f", o.get("packUuid").getAsString());
        assertEquals("11111111-2222-3333-4444-555555555555", o.get("carrierUuid").getAsString());
        assertEquals("2026-10-18T12:00:00Z", o.get("since").getAsString());
    }

    @Test
    void noneWritesExplicitNulls() throws Exception {
        Path file = dir.resolve("active.json");
        ActiveState.none(Instant.parse("2026-10-18T12:00:00Z")).write(file);
        JsonObject o = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        for (String key : new String[]{"tile", "pack", "packUuid", "carrierUuid"}) {
            assertTrue(o.has(key), key);
            assertTrue(o.get(key).isJsonNull(), key);
        }
        assertEquals(ActiveState.none(Instant.parse("2026-10-18T12:00:00Z")), ActiveState.read(file));
    }

    @Test
    void overwriteReplacesPreviousState() throws Exception {
        Path file = dir.resolve("active.json");
        Tile tile = BlueprintSelectorTest.CATALOG.get("SnowyIsland_A2_T02");
        ActiveState first = ActiveState.of(tile, null, Instant.now());
        first.write(file);
        ActiveState second = first.withCarrier("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");
        second.write(file);
        assertEquals(second, ActiveState.read(file));
        assertEquals(first.since(), ActiveState.read(file).since());
    }
}
