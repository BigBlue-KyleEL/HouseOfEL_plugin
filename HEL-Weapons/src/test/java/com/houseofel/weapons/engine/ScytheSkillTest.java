package com.houseofel.weapons.engine;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The plugin's numbers against what the pack builder wrote (tools/weapons/port_spike_packs.py). */
class ScytheSkillTest {
    private static List<String> lines(String file) throws IOException {
        try (var in = ScytheSkillTest.class.getResourceAsStream("/" + file)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
        }
    }

    @Test
    void sameSkillsAsThePack() throws IOException {
        Map<String, String> pack = new HashMap<>();
        for (String l : lines("scythe_skills.txt")) pack.put(l.split(" ")[1], l);
        for (ScytheSkill s : ScytheSkill.values()) {
            String name = s.name().toLowerCase(Locale.ROOT);
            assertEquals(s.id + " " + name + " " + s.lasts + " " + s.free + " " + (s.up ? "up" : "-"), pack.remove(name));
        }
        assertTrue(pack.isEmpty(), "skills only the pack knows: " + pack);
    }

    @Test
    void everyEffectTheCodeDrawsIsInThePack() throws IOException {
        List<String> have = lines("scythe_fx.txt").stream().map(l -> l.split(" ")[0]).toList();
        List<String> forms = List.of("slash_hit1", "slash_hit2", "hook_out", "hook_in", "hook_bite", "hook_wrap", "crescent", "cres_burst", "cres_dust",
                "cres_cut", "rift", "rift_open", "rift_open_up", "rift_shut", "rift_joined", "rift_pass", "rift_link");
        for (String f : forms) for (String k : List.of("_n", "_e")) assertTrue(have.contains(f + k), f + k);
        for (String d : List.of("veil", "veil_back", "veil_left", "veil_right")) {
            for (String k : List.of("_n", "_e")) {
                assertTrue(have.contains("line_" + d + k), d);
                assertTrue(have.contains("ghost_" + d + "_0" + k) && have.contains("ghost_" + d + "_1" + k), d);
            }
        }
        for (String f : List.of("cres_coil", "hook_side_e", "hook_wrap_small_e", "slash_eclipse_e", "exhale_cut", "eclipse_o", "eclipse_h", "exhale_o",
                "exhale_h", "sun_o", "sun_h")) assertTrue(have.contains(f), f);
    }

    @Test
    void numbersTheEffectsRead() {
        assertEquals(0 * 1000000 + 450 * 1000 + 160, ScytheSkill.rig(0, 0, 10));
        assertEquals(2 * 1000000 + 900 * 1000 + 999, ScytheSkill.rig(2, 90, 99), "straight down, longest");
        assertEquals(9 * 1000000, ScytheSkill.rig(9, -90, 0));
        assertEquals(0, ScytheSkill.mark(null, 5, 3));
        assertEquals(18 + 32 * 3 + 256 * 36, ScytheSkill.mark(ScytheSkill.ECLIPSE, 3, 36));
    }

    @Test
    void theSkyDarkensAndClears() {
        assertEquals(0, EclipseTimes.dusk(true, 0));
        assertEquals(4, EclipseTimes.dusk(true, 40));
        assertEquals(1, EclipseTimes.dusk(true, 41), "totality is bright");
        assertEquals(0, EclipseTimes.dusk(true, 60));
        assertEquals(0, EclipseTimes.dusk(true, 200));
        assertEquals(4, EclipseTimes.dusk(false, 14.6));
        assertEquals(0, EclipseTimes.dusk(false, 30));
    }
}
