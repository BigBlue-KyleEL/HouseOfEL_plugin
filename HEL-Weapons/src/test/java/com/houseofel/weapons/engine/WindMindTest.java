package com.houseofel.weapons.engine;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Which clip of the Wind Staff V2 plays when. */
class WindMindTest {
    private static final WindMind.Now STILL = new WindMind.Now(false, false, false), WALK = new WindMind.Now(true, true, false), RUN = new WindMind.Now(true, true, true);

    private final WindMind mind = new WindMind(new Random(3));
    private final List<String> sent = new ArrayList<>();

    private void go(int ticks, WindMind.Now now) {
        for (int i = 0; i < ticks; i++) {
            WindMind.Send s = mind.tick(now);
            if (s != null) sent.add(s.name());
        }
    }

    @Test
    void legs() {
        go(3, STILL);
        assertEquals("ready", sent.getFirst());
        go(10, WALK);
        assertTrue(sent.getLast().startsWith("walk"), sent.toString());
        go(10, RUN);
        assertTrue(sent.getLast().startsWith("run"), sent.toString());
        go(20, STILL);
        assertEquals("ready", mind.current());
    }

    /** Walking, a skill only takes her upper body; begun standing, it gives her legs back soon after she sets out. */
    @Test
    void skillsAndSteps() {
        go(5, WALK);
        mind.play("clear");
        go(3, WALK);
        assertEquals("clear_up", sent.getLast());
        go(60, STILL);
        for (String c : new String[]{"clear", "eye_start", "eye_throw", "kite_launch", "plant"}) {
            mind.play(c);
            go(3, STILL);
            assertEquals(c, sent.getLast());
            int t = 3;
            for (; mind.current().equals(c); t++) go(1, WALK);
            assertTrue(t >= 12 && t <= 46, c + " gave way after " + t);
            go(100, STILL);
        }
    }

    @Test
    void gustsTakeTurns() {
        go(2, STILL);
        List<String> kinds = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            int k = mind.gust();
            assertTrue(k >= 0 && k < 3);
            go(7, STILL);
            kinds.add(mind.current());
            assertEquals("gust_" + (char) ('a' + k), mind.current());
        }
        assertEquals(List.of("gust_a", "gust_b", "gust_c", "gust_a", "gust_c", "gust_b"), kinds);
    }

    @Test
    void theEyeRunsFromStartToThrow() {
        go(2, STILL);
        mind.play("eye_start");
        for (int t = 0; t < 136; t++) {
            mind.keep("eye", 3);
            go(1, STILL);
        }
        assertEquals("eye", mind.current());
        mind.play("eye_throw");
        go(2, STILL);
        assertEquals("eye_throw", mind.current());
        go(100, STILL);
        assertEquals("ready", mind.current());
    }

    @Test
    void breezeComesAndGoes() {
        go(2, STILL);
        mind.play("breeze_in");
        for (int t = 0; t < 30; t++) {
            mind.keep("breeze", 3);
            go(1, STILL);
        }
        assertEquals("breeze", mind.current());
        mind.drop("breeze");
        mind.play("breeze_out");
        go(2, STILL);
        assertEquals("breeze_out", mind.current());
    }

    @Test
    void idleMomentsComeByThemselves() {
        go(2000, STILL);
        assertTrue(sent.contains("idle_blow") || sent.contains("idle_twirl"), sent.toString());
        assertNotNull(WindMind.get("kite_end"));
        assertEquals(24, WindMind.CLIPS.size());
    }
}
