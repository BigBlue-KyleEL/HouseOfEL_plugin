package com.houseofel.blueprint;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** skip-allow-tiles: a skipped player sees only the allowed tiles; an empty list is all-or-nothing as before. */
class PerTileVisibilityTest {

    private static final String WORLD = "minecraft:overworld";
    /** Reach's box starts at x 0, Spore's at x 100. */
    private static final BlueprintSelector.Active REACH = active("Witch's Reach", 0);
    private static final BlueprintSelector.Active SPORE = active("NightShade Spore", 100);
    private static final List<BlueprintSelector.Active> BOTH = List.of(REACH, SPORE);

    private static BlueprintSelector.Active active(String id, int x) {
        return new BlueprintSelector.Active(new Tile(id, x, 60, 0, 10, 10, 10, WORLD, id + ".mcpack", null),
                new Placement(id, id, id + ".litematic", x, 60, 0, WORLD, "NONE", "NONE", null, "Kyle"));
    }

    private static SkipRule allow(String... tiles) {
        return SkipRule.of(List.of("Switch"), List.of(), List.of(tiles));
    }

    @Test
    void namesWithSpacesAndApostrophesFromYaml() {
        YamlConfiguration c = YamlConfiguration.loadConfiguration(new StringReader("""
                skip-allow-tiles:
                  - NightShade Spore
                  - Witch's Reach
                """));
        SkipRule r = SkipRule.of(List.of(), List.of(), c.getStringList("skip-allow-tiles"));
        assertTrue(r.allows("NightShade Spore"));
        assertTrue(r.allows("Witch's Reach"));
        assertTrue(r.allows("witch's reach"));
        assertFalse(r.allows("Potted Garden"));
        assertFalse(r.allows(null));
    }

    @Test
    void shippedConfigAllowsNothing() {
        YamlConfiguration c = YamlConfiguration.loadConfiguration(new InputStreamReader(
                getClass().getResourceAsStream("/config.yml"), StandardCharsets.UTF_8));
        assertTrue(c.isList("skip-allow-tiles"));
        assertTrue(c.getStringList("skip-allow-tiles").isEmpty());
    }

    @Test
    void whoSeesWhat() {
        SkipRule spore = allow("NightShade Spore");
        assertEquals(BOTH, HELBlueprint.visible(BOTH, true, false, spore), "not skipped: everything");
        assertEquals(List.of(SPORE), HELBlueprint.visible(BOTH, true, true, spore), "skipped: only the allowed one");
        assertEquals(List.of(), HELBlueprint.visible(List.of(REACH), true, true, spore), "and only while it is active");
        assertEquals(List.of(), HELBlueprint.visible(BOTH, false, false, spore), "Java: nothing");
        assertEquals(List.of(), HELBlueprint.visible(BOTH, true, true, allow()), "empty list: skipped sees nothing, as before");
        assertEquals(BOTH, HELBlueprint.visible(BOTH, true, false, allow()));
    }

    @Test
    void theNearestTileIgnoresOnesTheyCannotSee() {
        Collection<BlueprintSelector.Active> seen = HELBlueprint.visible(BOTH, true, true, allow("NightShade Spore"));
        assertEquals("Witch's Reach", HELBlueprint.nearest(BOTH, WORLD, 5, 65, 5).id());
        assertEquals("NightShade Spore", HELBlueprint.nearest(seen, WORLD, 5, 65, 5).id(), "standing inside the hidden one");
        assertNull(HELBlueprint.nearest(List.of(), WORLD, 5, 65, 5));
    }

    @Test
    void eachMarkerIsHiddenOnlyFromThoseWhoCannotSeeItsTile() {
        SkipRule spore = allow("NightShade Spore");
        UUID java = UUID.randomUUID();
        UUID phone = UUID.randomUUID();
        UUID onSwitch = UUID.randomUUID();
        List<BlueprintMarkers.Viewer> online = List.of(new BlueprintMarkers.Viewer(java, t -> false),
                new BlueprintMarkers.Viewer(phone, t -> true), new BlueprintMarkers.Viewer(onSwitch, spore::allows));
        BlueprintMarkersTest.FakeWorld w = new BlueprintMarkersTest.FakeWorld();
        BlueprintMarkers m = new BlueprintMarkers(w);
        Map<String, BlueprintMarkers.Spec> specs = new LinkedHashMap<>();
        specs.put("Witch's Reach", BlueprintMarkersTest.spec("Witch's Reach", 0, 0));
        specs.put("NightShade Spore", BlueprintMarkersTest.spec("NightShade Spore", 100, 0));
        m.reconcile(specs, online);
        assertEquals(Set.of(java, onSwitch), w.hiddenFrom.get(m.markerOf("Witch's Reach")));
        assertEquals(Set.of(java), w.hiddenFrom.get(m.markerOf("NightShade Spore")));

        UUID later = UUID.randomUUID();
        m.joined(new BlueprintMarkers.Viewer(later, spore::allows));
        assertTrue(w.hiddenFrom.get(m.markerOf("Witch's Reach")).contains(later));
        assertFalse(w.hiddenFrom.get(m.markerOf("NightShade Spore")).contains(later));
    }
}
