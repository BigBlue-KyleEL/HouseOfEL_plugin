package com.houseofel.weapons.engine;

import com.houseofel.weapons.fx.NaraFx;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Plugin, Bedrock pack and Java pack must have the same effects of the Sunset Bubbler V2, and mean the same by their numbers. */
class NaraFxTest {
    private static InputStreamReader open(String f) {
        return new InputStreamReader(NaraFxTest.class.getResourceAsStream(f), StandardCharsets.UTF_8);
    }

    private static TreeMap<String, Double> pack() throws IOException {
        TreeMap<String, Double> m = new TreeMap<>();
        try (var in = new java.io.BufferedReader(open("/nara_fx.txt"))) {
            in.lines().forEach(l -> m.put(l.split(" ")[0], Double.parseDouble(l.split(" ")[1])));
        }
        return m;
    }

    @Test
    void sameEffectsEverywhere() throws IOException {
        assertEquals(pack().keySet(), new HashSet<>(NaraFx.names()));
        assertEquals(NaraFx.names().size(), new HashSet<>(NaraFx.names()).size());
        NaraFrames java = new NaraFrames(open("/nara_java.json"));
        pack().forEach((n, life) -> {
            if (life == 0) return;
            NaraFrames.Sheet s = java.of(n), signs = java.of(n + "_sign");
            assertTrue(s != null || signs != null, n);
            assertEquals((int) Math.ceil(life), (s == null ? signs : s).frames().length, n);
        });
        // Iris takes x_s and x_n for the shine and bump maps of x and never loads them as pictures
        for (String n : java.names()) for (String end : new String[]{"_s", "_n"}) assertFalse(java.names().contains(n + end), n + end);
        for (String p : new String[]{"n", "s"}) {
            for (int k = 1; k <= 14; k++) assertNotNull(java.of("shield_" + p + "_" + k));
            assertNotNull(java.of("hold_" + p));
            assertNotNull(java.of("holdown_" + p));
        }
        for (String p : new String[]{"n", "s", "g"}) for (int k = 0; k <= 8; k++) assertNotNull(java.of("big_" + p + "_" + k));
        for (String n : Set.of("helmet", "air", "sun_ring", "sun_rays", "sun_moon", "rain_floor", "rain_beam", "rain_thread", "lift_rib", "lift_hoop", "lift_base", "raft", "soap"))
            assertNotNull(java.of(n), n);
        assertEquals(3 * NaraFrames.TALL.length, java.of("soap").frames().length);
        assertEquals(14, java.of("rain_thread").frames().length);
    }

    @Test
    void numbers() {
        assertEquals(450000, NaraNumbers.aim(0));
        assertEquals(0, NaraNumbers.aim(-90));
        assertEquals(900000, NaraNumbers.aim(95));
        assertEquals(280, NaraNumbers.big(2.8, 0, 0, false));
        assertEquals(138280, NaraNumbers.big(2.8, 8, 13, true));
        assertEquals(3520514, NaraNumbers.shield(14, 105, 2, 35));
        assertEquals(10003, NaraNumbers.soap(3, false, 1));
        assertEquals(2011, NaraNumbers.soap(1, true, 0.2));
        assertEquals(4, NaraFrames.soap(1, 100));
        assertEquals(14, NaraFrames.soap(3, 10));
        assertEquals(13, NaraFrames.soap(2, 900));
    }

    @Test
    void rings() {
        StaffRings r = new StaffRings(open("/nara_rings.txt"));
        assertEquals(42, r.count());
        assertTrue(r.at("shot_a", 1)[2] < -20, "in front of her");
        assertEquals(r.at("run", 20)[1], r.at("run", 99)[1]);
        assertNotNull(r.at("nobody knows this", 3));
    }

    @Test
    void carriedAnimalsGiveWay() {
        assertEquals(4.5, BubbleRules.room(d -> true, .8, 4.5, .45), 1e-9);
        assertEquals(.8, BubbleRules.room(d -> false, .8, 4.5, .45), 1e-9);
        assertEquals(2.6, BubbleRules.room(d -> d < 3, .8, 4.5, .45), 1e-6);
        assertEquals(.8, BubbleRules.room(d -> d > 2, .8, 4.5, .45), 1e-9, "never through a wall");
        double r = 4.5;
        for (int t = 0; t < 12; t++) r = BubbleRules.easeRadius(r, 1.5);
        assertTrue(r < 1.6 && r >= 1.5, "in quickly: " + r);
        for (int t = 0; t < 12; t++) r = BubbleRules.easeRadius(r, 4.5);
        assertTrue(r > 2.5 && r < 4, "out slowly: " + r);
        assertEquals(0, BubbleRules.smooth(-1));
        assertEquals(1, BubbleRules.smooth(2));
    }
}
