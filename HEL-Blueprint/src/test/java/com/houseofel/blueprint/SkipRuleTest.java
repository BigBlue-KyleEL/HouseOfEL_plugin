package com.houseofel.blueprint;

import org.bukkit.configuration.file.YamlConfiguration;
import org.geysermc.floodgate.util.DeviceOs;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class SkipRuleTest {

    private static boolean skips(SkipRule rule, DeviceOs device, String name) {
        return rule.skips(FloodgateCheck.names(device), name);
    }

    @Test
    void shippedConfigSkipsOnlySwitch() {
        YamlConfiguration c = YamlConfiguration.loadConfiguration(new InputStreamReader(
                getClass().getResourceAsStream("/config.yml"), StandardCharsets.UTF_8));
        assertTrue(c.isList("skip-devices") && c.isList("skip-players"));
        SkipRule r = SkipRule.of(c.getStringList("skip-devices"), c.getStringList("skip-players"), List.of());
        for (DeviceOs d : DeviceOs.values()) {
            assertEquals(d == DeviceOs.NX, skips(r, d, "Someone"), d.name());
        }
        assertTrue(r.unknown(FloodgateCheck.allDeviceNames()).isEmpty());
    }

    @Test
    void eitherDeviceNameWorksAndTyposAreFound() {
        assertTrue(skips(SkipRule.of(List.of("nx"), List.of(), List.of()), DeviceOs.NX, null));
        assertTrue(skips(SkipRule.of(List.of(" SWITCH "), List.of(), List.of()), DeviceOs.NX, null));
        SkipRule typo = SkipRule.of(List.of("Switchh", "Xbox"), List.of(), List.of());
        assertFalse(skips(typo, DeviceOs.NX, null));
        assertTrue(skips(typo, DeviceOs.XBOX, null));
        assertEquals(Set.of("switchh"), typo.unknown(FloodgateCheck.allDeviceNames()));
    }

    @Test
    void namedPlayersAreSkippedOnAnyDeviceWithOrWithoutTheDot() {
        SkipRule r = SkipRule.of(List.of(), List.of(".KyleEL9084"), List.of());
        assertTrue(skips(r, DeviceOs.UWP, "KyleEL9084"));
        assertTrue(skips(r, DeviceOs.UWP, ".kyleel9084"));
        assertFalse(skips(r, DeviceOs.UWP, "KyleEL"));
        assertFalse(skips(r, DeviceOs.NX, "Narashi12"));
    }

    @Test
    void noneSkipsNobody() {
        for (DeviceOs d : DeviceOs.values()) {
            assertFalse(skips(SkipRule.NONE, d, "Someone"));
        }
    }

    /** A skipped player is a non-viewer, so the marker code hides markers from them like from Java players. */
    @Test
    void markersAreHiddenFromASkippedPlayerWheneverTheyAppear() {
        UUID skipped = UUID.randomUUID();
        UUID phone = UUID.randomUUID();
        List<BlueprintMarkers.Viewer> online = List.of(
                new BlueprintMarkers.Viewer(skipped, t -> false), new BlueprintMarkers.Viewer(phone, t -> true));
        BlueprintMarkersTest.FakeWorld w = new BlueprintMarkersTest.FakeWorld();
        BlueprintMarkers m = new BlueprintMarkers(w);
        m.reconcile(Map.of("A", BlueprintMarkersTest.spec("A", 10, 10)), online);
        assertEquals(Set.of(skipped), w.hiddenFrom.get(m.markerOf("A")));
        UUID later = UUID.randomUUID();
        m.joined(new BlueprintMarkers.Viewer(later, t -> false));
        assertEquals(Set.of(skipped, later), w.hiddenFrom.get(m.markerOf("A")));
    }
}
