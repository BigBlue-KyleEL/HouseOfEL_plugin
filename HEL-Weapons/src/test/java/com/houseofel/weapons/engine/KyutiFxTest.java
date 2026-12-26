package com.houseofel.weapons.engine;

import com.houseofel.weapons.fx.KyutiFx;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Plugin, Bedrock pack and Java pack must have the same effects and clips of the Wind Staff V2. */
class KyutiFxTest {
    private static InputStreamReader open(String f) {
        return new InputStreamReader(KyutiFxTest.class.getResourceAsStream(f), StandardCharsets.UTF_8);
    }

    private static TreeMap<String, Integer> pack() throws IOException {
        TreeMap<String, Integer> m = new TreeMap<>();
        try (var in = new java.io.BufferedReader(open("/kyuti_fx.txt"))) {
            in.lines().forEach(l -> m.put(l.split(" ")[0], Integer.parseInt(l.split(" ")[1])));
        }
        return m;
    }

    @Test
    void sameEffectsEverywhere() throws IOException {
        assertEquals(pack(), new TreeMap<>(KyutiFx.lives()));
        KyutiFrames java = new KyutiFrames(open("/kyuti_java.json"));
        pack().forEach((n, life) -> {
            if (life == 0) return;
            boolean any = false;
            for (String kind : new String[]{"", "_sign", "_soft", "_soft_sign"}) {
                KyutiFrames.Sheet s = java.of(n + kind);
                if (s == null) continue;
                any = true;
                assertEquals((int) life, s.frames().length, n + kind);
            }
            assertTrue(any || List.of("post", "kite", "wings").contains(n), n);
        });
        // Iris takes x_s and x_n for the shine and bump maps of x and never loads them as pictures
        for (String n : java.names()) for (String end : new String[]{"_s", "_n"}) assertFalse(java.names().contains(n + end), n + end);
        for (String n : ("whirl storm_wheel storm_sail stormown_sail storm_b0 storm_b4 stormown_b0 stormown_b2 storm_ring storm_down stormown_down storm_leaf stormown_leaf "
                + "post_wind_swirl post_wind_floor post_wind_curl post_wind_bits breath_swirl breath_floor breath_bits digwind_swirl digwind_floor digwind_bits kite_line").split(" "))
            assertNotNull(java.of(n), n);
        for (String limb : new String[]{"post_p_", "kite_k_", "wings_g_"}) assertTrue(java.names().stream().anyMatch(n -> n.startsWith(limb) && java.of(n).path() != null), limb);
    }

    @Test
    void wheels() {
        StaffRings r = new StaffRings(open("/kyuti_wheels.txt"));
        assertEquals(WindMind.CLIPS.size(), r.count());
        for (String c : WindMind.CLIPS.keySet()) assertTrue(r.at(c, 0)[1] > 10 && r.at(c, 0)[1] < 90, c);
        assertTrue(r.at("breeze", 1)[2] < -20, "in front of her");
    }
}
