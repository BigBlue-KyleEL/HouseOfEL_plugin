package com.houseofel.weapons.engine;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Every moment of every effect has its Java picture (the resource is what the pack builder wrote). */
class ScytheFramesTest {
    private static ScytheFrames frames() throws IOException {
        try (var in = new InputStreamReader(ScytheFrames.class.getResourceAsStream("/scythe_java.json"), StandardCharsets.UTF_8)) {
            return new ScytheFrames(in);
        }
    }

    private static List<String> effects() throws IOException {
        try (var in = ScytheFrames.class.getResourceAsStream("/scythe_fx.txt")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
        }
    }

    @Test
    void everyEffectHasAFrameForEveryTickOfItsLife() throws IOException {
        ScytheFrames f = frames();
        for (String line : effects()) {
            String name = line.split(" ")[0];
            assertNotNull(f.of(name), name);
            if (line.endsWith("-")) continue;
            double life = Double.parseDouble(line.split(" ")[1]);
            int number = name.startsWith("line_") ? 96 : ScytheSkill.rig(0, 10, 10);
            for (int t = 0; t < life; t++) {
                int got = f.look(name, number, t, t, false).frame();
                assertTrue(got >= 0 || name.startsWith("line_") || name.startsWith("rift_link"), name + " tick " + t);
            }
        }
    }

    @Test
    void rigsHaveFramesForEveryLengthAndPhase() throws IOException {
        ScytheFrames f = frames();
        for (String form : List.of("_n", "_e")) {
            for (double blocks = 0; blocks < 26; blocks += .3) {
                for (int t = 0; t < 70; t++) {
                    assertTrue(f.look("hook_out" + form, ScytheSkill.rig(0, 5, blocks), t, t, false).frame() >= 0);
                    assertTrue(f.look("hook_in" + form, ScytheSkill.rig(1, 5, blocks), t, t, false).frame() >= 0);
                    assertTrue(f.look("hook_in" + form, ScytheSkill.rig(2, 5, blocks), t, t, false).frame() >= 0);
                    assertTrue(f.look("crescent" + form, ScytheSkill.rig(0, 5, blocks), t, t, false).frame() >= 0);
                    f.look("hook_side_e", ScytheSkill.rig(0, 5, blocks), t, t, false);
                    f.look("hook_out" + form, ScytheSkill.rig(3, 5, blocks), t, t, false);
                    f.look("hook_in" + form, ScytheSkill.rig(4, 5, blocks), t, t, false);
                    f.look("crescent" + form, ScytheSkill.rig(1, 5, blocks), t, t, false);
                }
            }
            for (int phase : new int[]{0, 1, 2, 3, 9}) for (int t = 0; t < 200; t++) for (boolean joined : new boolean[]{false, true}) {
                int got = f.look("rift" + form, ScytheSkill.rig(phase, 0, 0), t + 3, t, joined).frame();
                assertTrue(got >= 0 || phase == 9 && t >= 4, "rift phase " + phase + " tick " + t);
            }
        }
    }

    @Test
    void theHeldScytheHasAFrameForEveryTickOfEverySkill() throws IOException {
        ScytheFrames f = frames();
        for (ScytheSkill s : ScytheSkill.values()) for (int t = -1; t < s.lasts + 5; t++) assertTrue(f.hand(true, s, t) > 0 && f.hand(false, s, t) > 0, s + " " + t);
        assertEquals(f.hand(true, ScytheSkill.ECLIPSE, 60), f.hand(false, ScytheSkill.ECLIPSE, 60), "the change looks the same whatever her rules say");
    }

    @Test
    void theNumberComesApartAsItWasPutTogether() {
        int n = ScytheSkill.rig(3, -37.4, 12.5);
        assertEquals(3, ScytheFrames.phase(n));
        assertEquals(-37.4, ScytheFrames.pitch(n), .11);
        assertEquals(200, ScytheFrames.length(n));
        assertTrue(ScytheFrames.flown(8) > 160 && ScytheFrames.flown(8) < 170);
    }
}
