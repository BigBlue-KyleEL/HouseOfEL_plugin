package com.houseofel.weapons.engine;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The plugin's clip list and effect frames are the ones the pack builder made. */
class LeekClipTest {
    private static List<String> lines(String file) throws IOException {
        try (var in = LeekClipTest.class.getResourceAsStream("/" + file)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
        }
    }

    @Test
    void sameAsThePack() throws IOException {
        List<String> here = Arrays.stream(LeekClip.values())
                .map(c -> c.id + " " + c.clip() + " " + c.ticks + " " + (c.loop ? "loop" : "once") + " " + (c.up ? "up" : "-")).toList();
        assertEquals(lines("leek_clips.txt"), here);
    }

    @Test
    void everyEffectHasAFrameForEveryTick() throws IOException {
        ScytheFrames f;
        try (var in = new InputStreamReader(ScytheFrames.class.getResourceAsStream("/leek_java.json"), StandardCharsets.UTF_8)) {
            f = new ScytheFrames(in);
        }
        for (String l : lines("leek_fx.txt")) {
            String name = l.split(" ")[0];
            if (l.endsWith("-")) continue;                      // the aura: Java has its rings and sparks instead
            assertNotNull(f.of(name), name);
            int life = (int) Math.ceil(Double.parseDouble(l.split(" ")[1]));
            assertEquals(life, f.of(name).byTick().lastKey() + 1, name);
            for (int t = 0; t < life; t++) assertTrue(f.look(name, 0, t, t, false).frame() >= 0, name + " tick " + t);
        }
        for (int t = 0; t < 100; t++) assertTrue(f.look("leek_sparks", 0, t, t, false).frame() >= 0);
        assertNotNull(f.of("leek_ring0"));
        assertNotNull(f.of("leek_ring1"));
    }

    @Test
    void theNumberOnHisPlayer() {
        int n = LeekClip.mark(LeekClip.CHOP_SWING, 6, 40);
        assertEquals(LeekClip.CHOP_SWING.id, n % 64);
        assertEquals(2, n / 64 % 4);
        assertEquals(40, n / 256);
        assertEquals(0, LeekClip.mark(null, 3, 1));
    }

    @Test
    void loopsComeAgainAtTheEndOfARound() {
        for (LeekClip c : LeekClip.values()) if (c.loop) assertTrue(c.again() % c.ticks == 0 && c.again() >= 78, c.clip());
    }
}
