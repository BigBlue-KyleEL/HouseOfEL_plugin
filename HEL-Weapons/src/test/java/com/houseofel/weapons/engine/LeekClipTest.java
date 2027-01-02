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
            if (name.equals("leek_note")) {                     // twenty-five kinds and places, then five that fly
                for (int n = 0; n < 50; n++) {
                    if (n % 10 > 4) continue;
                    for (int t = 0; t < life; t++) assertTrue(f.look(name, ScytheSkill.rig(1 + n, 12, 0), t, t, false).frame() >= 0, name + " tick " + t);
                }
                continue;
            }
            if (name.equals("leek_tail") || name.equals("leek_rush")) {
                for (int n = 0; n < (name.equals("leek_tail") ? 6 : 2); n++)
                    for (int t = 0; t < (name.equals("leek_tail") ? SonicHop.TAIL_TICKS[n % 3] : 30); t++)
                        assertTrue(f.look(name, ScytheSkill.rig(1 + n, -30, 20), t, t, false).frame() >= 0, name + n + " tick " + t);
                continue;
            }
            if (name.equals("leek_giant") || name.equals("leek_rider") || name.startsWith("leek_fed")) {   // ChopLook picks these itself
                int of = name.equals("leek_giant") ? ChopSwing.END : ChopPath.LANDED;
                if (name.startsWith("leek_fed")) for (int t = 0; t < 10; t++) assertNotNull(f.of(name).frames().get("r" + t));
                else {
                    for (int t = 0; t < ChopPath.STANCE; t += 2) assertNotNull(f.of(name).frames().get("s" + t), name + t);
                    for (int t = 0; t < of; t++) assertNotNull(f.of(name).frames().get("w" + t), name + t);
                }
                continue;
            }
            if (name.equals("leek_echo")) {                     // five copies running, one standing still
                for (int n = 0; n < 6; n++) for (int t = n % 5 == 0 ? 0 : EchoPath.BREATH; t < EchoPath.TICKS; t++)
                    assertTrue(f.look(name, ScytheSkill.rig(1 + n, 0, 0), t, t, false).frame() >= 0, name + n + " tick " + t);
                continue;
            }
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
